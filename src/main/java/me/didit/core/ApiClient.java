package me.didit.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.net.ssl.SSLHandshakeException;
import me.didit.errors.ApiConnectionException;
import me.didit.errors.ApiStatusException;
import me.didit.errors.ApiTimeoutException;
import me.didit.errors.ConfigurationException;
import me.didit.errors.DiditException;
import me.didit.errors.UnexpectedResponseException;
import org.jspecify.annotations.Nullable;

/**
 * Sends API requests: credentials, headers, retries, timeouts, errors and logging (DESIGN 6 and 7).
 * Shared by every resource of a client; thread-safe. Used by the generated resources, not meant for
 * direct use.
 */
public final class ApiClient {
  static final Duration INITIAL_BACKOFF = Duration.ofMillis(500);
  static final Duration MAX_BACKOFF = Duration.ofSeconds(8);
  static final Duration MAX_RETRY_AFTER = Duration.ofSeconds(60);
  private static final byte[] EMPTY_BODY = new byte[0];
  private static final String REDACTED = "[REDACTED]";
  private static final System.Logger LOGGER = System.getLogger("me.didit");

  private final ClientOptions options;

  /**
   * Creates the client.
   *
   * @param options the client options
   */
  public ApiClient(ClientOptions options) {
    this.options = options;
  }

  /**
   * The client options.
   *
   * @return the options
   */
  public ClientOptions options() {
    return options;
  }

  /**
   * Sends a request and waits for the result.
   *
   * @param <T> the result type
   * @param request what to send
   * @param requestOptions per-request overrides
   * @param handler parses a successful response
   * @return the parsed response
   * @throws DiditException when the request fails
   */
  public <T extends @Nullable Object> RawResponse<T> execute(
      ApiRequest request, RequestOptions requestOptions, ResponseHandler<T> handler) {
    return await(executeAsync(request, requestOptions, handler));
  }

  /**
   * Sends a request.
   *
   * @param <T> the result type
   * @param request what to send
   * @param requestOptions per-request overrides
   * @param handler parses a successful response
   * @return a future completed with the parsed response, or with a {@link DiditException}
   */
  public <T extends @Nullable Object> CompletableFuture<RawResponse<T>> executeAsync(
      ApiRequest request, RequestOptions requestOptions, ResponseHandler<T> handler) {
    return send(request, requestOptions, handler, null);
  }

  <T extends @Nullable Object> CompletableFuture<RawResponse<T>> send(
      ApiRequest request,
      RequestOptions requestOptions,
      ResponseHandler<T> handler,
      @Nullable URI target) {
    Prepared prepared;
    try {
      prepared = prepare(request, requestOptions, handler.streaming(), target);
    } catch (RuntimeException e) {
      return CompletableFuture.failedFuture(e);
    }
    CompletableFuture<RawResponse<T>> result = new CompletableFuture<>();
    attempt(prepared, request, requestOptions, handler, 0, System.nanoTime(), result);
    return result;
  }

  static <T> T await(CompletableFuture<T> future) {
    try {
      return future.get();
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new ApiConnectionException("Interrupted while waiting for the response", e);
    } catch (ExecutionException e) {
      throw rethrow(e.getCause());
    }
  }

  static RuntimeException rethrow(@Nullable Throwable cause) {
    Throwable t = cause == null ? null : unwrap(cause);
    if (t instanceof RuntimeException) {
      return (RuntimeException) t;
    }
    if (t instanceof Error) {
      throw (Error) t;
    }
    return new DiditException("Request failed", t);
  }

  // -- preparation -------------------------------------------------------------

  static final class Prepared {
    final String method;
    final URI uri;
    final Map<String, List<String>> headers;
    final byte[] body;
    final Duration timeout;
    final int maxRetries;
    final boolean streaming;
    final String logPath;
    final boolean hasIdempotencyKey;
    final List<String> secrets;

    Prepared(
        String method,
        URI uri,
        Map<String, List<String>> headers,
        byte[] body,
        Duration timeout,
        int maxRetries,
        boolean streaming,
        String logPath,
        boolean hasIdempotencyKey,
        List<String> secrets) {
      this.method = method;
      this.uri = uri;
      this.headers = headers;
      this.body = body;
      this.timeout = timeout;
      this.maxRetries = maxRetries;
      this.streaming = streaming;
      this.logPath = logPath;
      this.hasIdempotencyKey = hasIdempotencyKey;
      this.secrets = secrets;
    }
  }

  URI baseFor(ApiRequest request) {
    return request.api == ApiRequest.Api.ACCOUNT ? options.accountBaseUrl() : options.baseUrl();
  }

  Prepared prepare(ApiRequest request, RequestOptions ro, boolean streaming, @Nullable URI target) {
    URI base = baseFor(request);
    Map<String, List<String>> headers = new LinkedHashMap<>();
    put(
        headers,
        "Accept",
        request.accept == null ? "application/json" : request.accept + ", application/json");
    put(headers, "User-Agent", Platform.userAgent());
    put(headers, "X-Didit-Client", "java/" + Version.VERSION);
    switch (request.auth) {
      case API_KEY:
        String apiKey =
            ro.apiKey()
                .or(options::apiKey)
                .orElseThrow(
                    () ->
                        new ConfigurationException(
                            "No API key: pass apiKey(...) to the client or set DIDIT_API_KEY"));
        put(headers, "x-api-key", apiKey);
        break;
      case ACCOUNT_TOKEN:
        String token =
            ro.accountToken()
                .or(options::accountToken)
                .orElseThrow(
                    () ->
                        new ConfigurationException(
                            "No account token: pass accountToken(...) with the token from"
                                + " account().login(...)"));
        put(headers, "Authorization", "Bearer " + token);
        break;
      case NONE:
        break;
    }

    String path = Paths.expand(request, ro, options);
    boolean hasHeaderOrQueryFields =
        !request.headerFields.isEmpty() || !request.queryFields.isEmpty();
    ObjectNode fields;
    if (request.params == null) {
      fields =
          request.bodyEncoding == ApiRequest.BodyEncoding.NONE
              ? null
              : Json.MAPPER.createObjectNode();
    } else {
      // Only deep-copy when header/query extraction mutates the node; otherwise serialize in place.
      fields = hasHeaderOrQueryFields ? request.params.json.deepCopy() : request.params.json;
    }
    Map<String, List<FileUpload>> files =
        request.params == null ? Map.of() : request.params._files();

    if (fields != null) {
      for (Map.Entry<String, String> header : request.headerFields.entrySet()) {
        JsonNode value = fields.remove(header.getValue());
        if (value != null && !value.isNull()) {
          put(headers, header.getKey(), value.isTextual() ? value.asText() : value.toString());
        }
      }
    }
    List<String[]> query = null;
    if ((fields != null && !request.queryFields.isEmpty()) || !ro.queryParams().isEmpty()) {
      query = new ArrayList<>();
      if (fields != null) {
        for (Map.Entry<String, String> queryField : request.queryFields.entrySet()) {
          JsonNode value = fields.remove(queryField.getValue());
          if (value != null && !value.isNull()) {
            addQuery(query, queryField.getKey(), value);
          }
        }
      }
      for (Map.Entry<String, String> extra : ro.queryParams().entrySet()) {
        query.add(new String[] {extra.getKey(), extra.getValue()});
      }
    }

    URI uri;
    if (target != null) {
      uri = Paths.sameOrigin(base, target);
    } else if (query == null || query.isEmpty()) {
      uri = URI.create(base.toString() + path);
    } else {
      uri = URI.create(base.toString() + path + Paths.queryString(query));
    }

    byte[] body = EMPTY_BODY;
    ApiRequest.BodyEncoding encoding = request.bodyEncoding;
    if (encoding == ApiRequest.BodyEncoding.JSON_OR_MULTIPART) {
      encoding = files.isEmpty() ? ApiRequest.BodyEncoding.JSON : ApiRequest.BodyEncoding.MULTIPART;
    }
    if (encoding == ApiRequest.BodyEncoding.JSON && fields != null) {
      body = Json.writeBytes(fields);
      put(headers, "Content-Type", "application/json");
    } else if (encoding == ApiRequest.BodyEncoding.MULTIPART && fields != null) {
      Multipart multipart = Multipart.encode(fields, files);
      body = multipart.body();
      put(headers, "Content-Type", multipart.contentType());
    }

    for (Map.Entry<String, String> header : options.defaultHeaders().entrySet()) {
      if (!header.getKey().equalsIgnoreCase(IDEMPOTENCY_KEY)) {
        replace(headers, header.getKey(), header.getValue());
      }
    }
    for (Map.Entry<String, String> header : ro.headers().entrySet()) {
      replace(headers, header.getKey(), header.getValue());
    }
    ro.idempotencyKey().ifPresent(key -> replace(headers, IDEMPOTENCY_KEY, key));
    boolean keyed = settleIdempotencyKey(headers, request.method);
    List<String> secrets = collectSecrets(ro, options, headers);
    String rawPath = uri.getRawPath();
    String diagnosticPath = redactPath(rawPath == null ? "" : rawPath, secrets);
    return new Prepared(
        request.method,
        uri,
        Collections.unmodifiableMap(headers),
        body,
        ro.timeout().orElse(options.timeout()),
        ro.maxRetries().orElse(options.maxRetries()),
        streaming,
        request.method + " " + diagnosticPath,
        keyed,
        secrets);
  }

  private static List<String> collectSecrets(
      RequestOptions ro, ClientOptions options, Map<String, List<String>> headers) {
    Set<String> secrets = new LinkedHashSet<>(4);
    addSecret(secrets, ro.apiKey().or(options::apiKey).orElse(null));
    addSecret(secrets, ro.accountToken().or(options::accountToken).orElse(null));
    for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
      String name = entry.getKey();
      if (name.equalsIgnoreCase("x-api-key")) {
        for (String value : entry.getValue()) {
          addSecret(secrets, value);
        }
      } else if (name.equalsIgnoreCase("authorization")
          || name.equalsIgnoreCase("proxy-authorization")) {
        for (String value : entry.getValue()) {
          addAuthHeaderSecret(secrets, value);
        }
      }
    }
    return secrets.isEmpty() ? List.of() : List.copyOf(secrets);
  }

  private static void addSecret(Set<String> secrets, @Nullable String value) {
    if (value == null) {
      return;
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      return;
    }
    secrets.add(value);
    secrets.add(trimmed);
  }

  private static void addAuthHeaderSecret(Set<String> secrets, @Nullable String value) {
    if (value == null) {
      return;
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      return;
    }
    int sep = firstSpaceOrTab(trimmed, 0);
    if (sep >= 0) {
      int credStart = sep + 1;
      while (credStart < trimmed.length()
          && (trimmed.charAt(credStart) == ' ' || trimmed.charAt(credStart) == '\t')) {
        credStart++;
      }
      addSecret(secrets, trimmed.substring(credStart));
    } else if (!trimmed.equalsIgnoreCase("Bearer") && !trimmed.equalsIgnoreCase("Basic")) {
      addSecret(secrets, value);
    }
  }

  private static int firstSpaceOrTab(String value, int fromIndex) {
    for (int i = fromIndex; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == ' ' || c == '\t') {
        return i;
      }
    }
    return -1;
  }

  private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  /**
   * Settles the effective {@code Idempotency-Key} on the merged headers (DESIGN 6 and 7): one
   * header with the highest-precedence value, validated whatever its source, and dropped on any
   * method other than POST, PUT, PATCH and DELETE.
   *
   * @return true when the request carries a key
   */
  private static boolean settleIdempotencyKey(Map<String, List<String>> headers, String method) {
    String key = null;
    for (Map.Entry<String, List<String>> header : headers.entrySet()) {
      if (header.getKey().equalsIgnoreCase(IDEMPOTENCY_KEY) && !header.getValue().isEmpty()) {
        key = header.getValue().get(header.getValue().size() - 1);
      }
    }
    if (key == null) {
      return false;
    }
    headers.keySet().removeIf(k -> k.equalsIgnoreCase(IDEMPOTENCY_KEY));
    if (!RequestOptions.isValidIdempotencyKey(key)) {
      throw new ConfigurationException(
          "Idempotency-Key must be a string of 1 to 255 printable ASCII characters that neither"
              + " start nor end with a space");
    }
    boolean allowed =
        method.equals("POST")
            || method.equals("PUT")
            || method.equals("PATCH")
            || method.equals("DELETE");
    if (allowed) {
      put(headers, IDEMPOTENCY_KEY, key);
    }
    return allowed;
  }

  private static void addQuery(List<String[]> query, String field, JsonNode value) {
    if (value.isArray()) {
      for (JsonNode item : value) {
        if (!item.isNull()) {
          addQuery(query, field, item);
        }
      }
    } else if (value.isTextual()) {
      query.add(new String[] {field, value.asText()});
    } else if (value.isNumber()) {
      query.add(new String[] {field, value.decimalValue().toPlainString()});
    } else {
      query.add(new String[] {field, value.toString()});
    }
  }

  private static void put(Map<String, List<String>> headers, String name, String value) {
    List<String> existing = headers.get(name);
    if (existing == null) {
      headers.put(name, List.of(value));
    } else if (existing instanceof ArrayList) {
      existing.add(value);
    } else {
      List<String> mutable = new ArrayList<>(existing.size() + 1);
      mutable.addAll(existing);
      mutable.add(value);
      headers.put(name, mutable);
    }
  }

  private static void replace(Map<String, List<String>> headers, String name, String value) {
    headers.keySet().removeIf(k -> k.equalsIgnoreCase(name));
    put(headers, name, value);
  }

  // -- sending -----------------------------------------------------------------

  private <T extends @Nullable Object> void attempt(
      Prepared prepared,
      ApiRequest request,
      RequestOptions ro,
      ResponseHandler<T> handler,
      int retry,
      long started,
      CompletableFuture<RawResponse<T>> result) {
    if (result.isDone()) {
      return; // cancelled by the caller
    }
    TransportRequest transportRequest =
        new TransportRequest(
            prepared.method,
            prepared.uri,
            prepared.headers,
            prepared.body,
            prepared.timeout,
            prepared.streaming,
            false);
    CompletableFuture<TransportResponse> sent;
    try {
      sent = options.transport().send(transportRequest);
    } catch (RuntimeException e) {
      sent = CompletableFuture.failedFuture(e);
    }
    CompletableFuture<TransportResponse> inFlight = sent;
    CompletableFuture<?> unused =
        result.whenComplete(
            (r, e) -> {
              if (e instanceof CancellationException) {
                inFlight.cancel(true);
              }
            });
    CompletableFuture<?> unusedAttempt =
        sent.orTimeout(prepared.timeout.toMillis() + 50, TimeUnit.MILLISECONDS)
            .whenComplete(
                (response, error) -> {
                  try {
                    if (error != null) {
                      inFlight.cancel(true);
                      onFailure(prepared, request, ro, handler, retry, started, result, error);
                    } else {
                      onResponse(prepared, request, ro, handler, retry, started, result, response);
                    }
                  } catch (RuntimeException t) {
                    result.completeExceptionally(sanitizeCallbackFailure(t, prepared));
                  } catch (Throwable t) {
                    result.completeExceptionally(t);
                  }
                });
  }

  private <T extends @Nullable Object> void onFailure(
      Prepared prepared,
      ApiRequest request,
      RequestOptions ro,
      ResponseHandler<T> handler,
      int retry,
      long started,
      CompletableFuture<RawResponse<T>> result,
      Throwable error) {
    Throwable cause = unwrap(error);
    boolean timeout = cause instanceof TimeoutException || cause instanceof HttpTimeoutException;
    boolean beforeSending = RetryPolicy.failedBeforeSending(cause);
    boolean retryable = beforeSending || request.idempotent() || prepared.hasIdempotencyKey;
    if (!(cause instanceof IOException) && !(cause instanceof TimeoutException)) {
      retryable = false; // a bug or a misconfigured transport, not a network failure
    }
    if (retryable && retry < prepared.maxRetries) {
      scheduleRetry(prepared, request, ro, handler, retry, started, result, Optional.empty());
      return;
    }
    DiditException failure;
    if (timeout && !(cause instanceof HttpConnectTimeoutException)) {
      failure =
          new ApiTimeoutException(
              "Request timed out after " + prepared.timeout.toMillis() + " ms: " + prepared.logPath,
              sanitizeTransportCause(cause, prepared.secrets));
    } else if (cause instanceof IOException || cause instanceof TimeoutException) {
      String detail =
          prepared.secrets.isEmpty() ? describe(cause) : cause.getClass().getSimpleName();
      failure =
          new ApiConnectionException(
              "Connection error on " + prepared.logPath + ": " + detail,
              sanitizeTransportCause(cause, prepared.secrets));
    } else if (cause instanceof DiditException) {
      failure = sanitizeDiditFailure((DiditException) cause, prepared);
    } else {
      String detail = prepared.secrets.isEmpty() ? "" : ": " + cause.getClass().getSimpleName();
      failure =
          new ApiConnectionException(
              "Request failed: " + prepared.logPath + detail,
              sanitizeTransportCause(cause, prepared.secrets));
    }
    log(prepared, retry, started, failure.getClass().getSimpleName(), Optional.empty());
    result.completeExceptionally(failure);
  }

  private <T extends @Nullable Object> void onResponse(
      Prepared prepared,
      ApiRequest request,
      RequestOptions ro,
      ResponseHandler<T> handler,
      int retry,
      long started,
      CompletableFuture<RawResponse<T>> result,
      TransportResponse response) {
    int status = response.statusCode();
    Headers headers = response.headers();
    if (status >= 200 && status < 300) {
      log(prepared, retry, started, Integer.toString(status), headers.requestId());
      SuccessResponse success;
      try {
        success =
            new SuccessResponse(
                this,
                request,
                ro,
                prepared.uri,
                response,
                handler.streaming(),
                !prepared.secrets.isEmpty());
      } catch (IOException | RuntimeException e) {
        closeQuietly(response);
        result.completeExceptionally(sanitizeBodyReadFailure(e, prepared));
        return;
      }
      try {
        T data = handler.handle(success);
        result.complete(new RawResponse<>(status, headers, data));
      } catch (UnexpectedResponseException e) {
        closeQuietly(response);
        result.completeExceptionally(sanitizeUnexpectedResponse(e, prepared));
      } catch (RuntimeException e) {
        closeQuietly(response);
        result.completeExceptionally(sanitizeDecodeFailure(e, prepared));
      }
      return;
    }
    boolean safeToRepeat = request.idempotent() || prepared.hasIdempotencyKey;
    byte[] bytes = null;
    if (status == 409 && prepared.hasIdempotencyKey && retry < prepared.maxRetries) {
      bytes = readBodyQuietly(response);
      if (isKeyInProgress(bytes)) {
        scheduleRetry(
            prepared,
            request,
            ro,
            handler,
            retry,
            started,
            result,
            headers.firstValue("Retry-After"));
        return;
      }
    }
    if (RetryPolicy.retryableStatus(status, safeToRepeat) && retry < prepared.maxRetries) {
      closeQuietly(response);
      scheduleRetry(
          prepared,
          request,
          ro,
          handler,
          retry,
          started,
          result,
          headers.firstValue("Retry-After"));
      return;
    }
    if (bytes == null) {
      bytes = readBodyQuietly(response);
    }
    JsonNode body = null;
    if (bytes.length > 0) {
      if (prepared.secrets.isEmpty()) {
        try {
          body = Json.parse(bytes);
        } catch (UnexpectedResponseException e) {
          body = Json.nodes().textNode(new String(bytes, StandardCharsets.UTF_8));
        }
      } else {
        try {
          JsonNode parsed = Json.parseStrict(bytes);
          body =
              parsed.isMissingNode()
                  ? Json.nodes()
                      .textNode(
                          redactText(new String(bytes, StandardCharsets.UTF_8), prepared.secrets))
                  : redactJson(parsed, prepared.secrets);
        } catch (UnexpectedResponseException | StackOverflowError e) {
          body =
              Json.nodes()
                  .textNode(
                      redactText(new String(bytes, StandardCharsets.UTF_8), prepared.secrets));
        }
      }
    }
    Headers cleanHeaders = redactHeaders(headers, prepared.secrets);
    log(prepared, retry, started, Integer.toString(status), cleanHeaders.requestId());
    result.completeExceptionally(
        ApiStatusException.create(status, body, cleanHeaders, prepared.logPath));
  }

  private static byte[] readBodyQuietly(TransportResponse response) {
    try {
      return response.readBody();
    } catch (IOException | RuntimeException e) {
      closeQuietly(response);
      return EMPTY_BODY;
    }
  }

  private static void closeQuietly(TransportResponse response) {
    try {
      response.close();
    } catch (RuntimeException e) {
      // Nothing useful to do: the response is being discarded.
    }
  }

  /** True for a 409 whose JSON {@code code} is {@code idempotency_key_in_progress}. */
  private static boolean isKeyInProgress(byte[] bytes) {
    if (bytes.length == 0) {
      return false;
    }
    try {
      JsonNode code = Json.parse(bytes).get("code");
      return code != null
          && code.isTextual()
          && code.asText().equals("idempotency_key_in_progress");
    } catch (RuntimeException e) {
      return false;
    }
  }

  private <T extends @Nullable Object> void scheduleRetry(
      Prepared prepared,
      ApiRequest request,
      RequestOptions ro,
      ResponseHandler<T> handler,
      int retry,
      long started,
      CompletableFuture<RawResponse<T>> result,
      Optional<String> retryAfter) {
    Duration delay =
        RetryPolicy.delay(retry, retryAfter, ThreadLocalRandom.current().nextDouble(), now());
    if (options.debugLogging()) {
      LOGGER.log(
          System.Logger.Level.INFO,
          "didit: retrying {0} in {1} ms (retry {2} of {3})",
          prepared.logPath,
          delay.toMillis(),
          retry + 1,
          prepared.maxRetries);
    }
    CompletableFuture<?> unused =
        CompletableFuture.runAsync(
            () -> attempt(prepared, request, ro, handler, retry + 1, started, result),
            options.scheduler().after(delay));
  }

  static ZonedDateTime now() {
    return ZonedDateTime.now(java.time.ZoneOffset.UTC);
  }

  private void log(
      Prepared prepared, int retry, long started, String outcome, Optional<String> requestId) {
    if (!options.debugLogging()) {
      return;
    }
    long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    LOGGER.log(
        System.Logger.Level.INFO,
        "didit: {0} -> {1} in {2} ms, retries {3}, request id {4}",
        prepared.logPath,
        outcome,
        millis,
        retry,
        requestId.map(id -> redactText(id, prepared.secrets)).orElse("none"));
  }

  private static Throwable unwrap(Throwable error) {
    Throwable t = error;
    while ((t instanceof CompletionException || t instanceof ExecutionException)
        && t.getCause() != null) {
      t = t.getCause();
    }
    return t;
  }

  private static String describe(Throwable cause) {
    String message = cause.getMessage();
    return cause.getClass().getSimpleName() + (message == null ? "" : " (" + message + ")");
  }

  private static Throwable sanitizeTransportCause(Throwable cause, List<String> secrets) {
    if (secrets.isEmpty()) {
      return cause;
    }
    return new IOException("transport failure (details withheld)");
  }

  private static DiditException sanitizeDiditFailure(DiditException cause, Prepared prepared) {
    if (prepared.secrets.isEmpty()) {
      return cause;
    }
    if (cause instanceof ApiStatusException) {
      return sanitizeStatusException((ApiStatusException) cause, prepared);
    }
    if (cause instanceof ApiTimeoutException) {
      return new ApiTimeoutException(
          "Request timed out after " + prepared.timeout.toMillis() + " ms: " + prepared.logPath,
          sanitizeTransportCause(cause, prepared.secrets));
    }
    if (cause instanceof UnexpectedResponseException) {
      return sanitizeUnexpectedResponse((UnexpectedResponseException) cause, prepared);
    }
    return new ApiConnectionException(
        "Request failed: " + prepared.logPath + ": " + cause.getClass().getSimpleName(),
        sanitizeTransportCause(cause, prepared.secrets));
  }

  private static ApiStatusException sanitizeStatusException(
      ApiStatusException e, Prepared prepared) {
    JsonNode cleanBody =
        e.body()
            .map(
                body -> {
                  try {
                    return redactJson(body, prepared.secrets);
                  } catch (StackOverflowError err) {
                    return Json.nodes().textNode(REDACTED);
                  }
                })
            .orElse(null);
    Headers cleanHeaders = redactHeaders(e.headers(), prepared.secrets);
    return ApiStatusException.create(e.statusCode(), cleanBody, cleanHeaders, prepared.logPath);
  }

  private static DiditException sanitizeBodyReadFailure(Exception e, Prepared prepared) {
    if (e instanceof DiditException) {
      return sanitizeDiditFailure((DiditException) e, prepared);
    }
    return new ApiConnectionException(
        "Failed to read the response of " + prepared.logPath,
        sanitizeTransportCause(e, prepared.secrets));
  }

  private static RuntimeException sanitizeDecodeFailure(RuntimeException e, Prepared prepared) {
    if (prepared.secrets.isEmpty()) {
      return e;
    }
    if (e instanceof ApiStatusException) {
      return sanitizeStatusException((ApiStatusException) e, prepared);
    }
    if (e instanceof ApiTimeoutException || e instanceof ApiConnectionException) {
      return sanitizeDiditFailure((DiditException) e, prepared);
    }
    if (e instanceof UnexpectedResponseException) {
      return sanitizeUnexpectedResponse((UnexpectedResponseException) e, prepared);
    }
    return new UnexpectedResponseException(
        "Failed to decode response from " + prepared.logPath + ": " + e.getClass().getSimpleName());
  }

  private static RuntimeException sanitizeCallbackFailure(RuntimeException e, Prepared prepared) {
    if (prepared.secrets.isEmpty()) {
      return e;
    }
    if (e instanceof DiditException) {
      return sanitizeDiditFailure((DiditException) e, prepared);
    }
    return new ApiConnectionException(
        "Request failed: " + prepared.logPath + ": " + e.getClass().getSimpleName(),
        sanitizeTransportCause(e, prepared.secrets));
  }

  UnexpectedResponseException sanitizeUnexpectedForRequest(
      UnexpectedResponseException e, RequestOptions ro) {
    List<String> secrets = collectSecrets(ro, options, mergedAuthHeaders(ro, options));
    if (secrets.isEmpty()) {
      return e;
    }
    return redactUnexpectedChain(e, secretSpellings(secrets));
  }

  private static Map<String, List<String>> mergedAuthHeaders(
      RequestOptions ro, ClientOptions options) {
    Map<String, List<String>> headers = new LinkedHashMap<>();
    for (Map.Entry<String, String> header : options.defaultHeaders().entrySet()) {
      replace(headers, header.getKey(), header.getValue());
    }
    for (Map.Entry<String, String> header : ro.headers().entrySet()) {
      replace(headers, header.getKey(), header.getValue());
    }
    return headers;
  }

  private static UnexpectedResponseException sanitizeUnexpectedResponse(
      UnexpectedResponseException e, Prepared prepared) {
    if (prepared.secrets.isEmpty()) {
      return e;
    }
    for (Throwable t = e.getCause(); t != null; t = t.getCause()) {
      if (t instanceof IOException) {
        // Jackson parser exceptions can quote unquoted fragments of echoed credentials.
        return new UnexpectedResponseException("Invalid JSON response from " + prepared.logPath);
      }
    }
    return redactUnexpectedChain(e, secretSpellings(prepared.secrets));
  }

  private static UnexpectedResponseException redactUnexpectedChain(
      UnexpectedResponseException e, List<String> needles) {
    String message =
        e.getMessage() == null ? "Unexpected response" : redactSpans(e.getMessage(), needles, true);
    Throwable cause = e.getCause();
    if (cause instanceof UnexpectedResponseException) {
      return new UnexpectedResponseException(
          message, redactUnexpectedChain((UnexpectedResponseException) cause, needles));
    }
    return new UnexpectedResponseException(message);
  }

  private static List<String> secretSpellings(List<String> secrets) {
    Set<String> out = new LinkedHashSet<>(secrets.size() * 2);
    for (String secret : secrets) {
      if (secret.isEmpty()) {
        continue;
      }
      out.add(secret);
      String jsonEscaped = Json.write(Json.nodes().textNode(secret));
      if (jsonEscaped.length() >= 2) {
        String inner = jsonEscaped.substring(1, jsonEscaped.length() - 1);
        if (!inner.isEmpty()) {
          out.add(inner);
          if (inner.indexOf('/') >= 0) {
            out.add(inner.replace("/", "\\/"));
          }
        }
      }
      String rfc3986 = Paths.encode(secret);
      if (!rfc3986.isEmpty()) {
        out.add(rfc3986);
      }
      String formEncoded = URLEncoder.encode(secret, StandardCharsets.UTF_8);
      if (!formEncoded.isEmpty()) {
        out.add(formEncoded);
        if (formEncoded.indexOf('+') >= 0) {
          out.add(formEncoded.replace("+", "%20"));
        }
      }
    }
    return new ArrayList<>(out);
  }

  private static String redactText(String text, List<String> secrets) {
    if (text.isEmpty() || secrets.isEmpty()) {
      return text;
    }
    return redactSpans(text, secretSpellings(secrets), false);
  }

  private static final int MIN_FRAGMENT_NEEDLE_LENGTH = 8;
  private static final int MIN_EOF_FRAGMENT_LENGTH = 6;
  private static final int MIN_INTERIOR_FRAGMENT_FLOOR = 7;
  private static final int MAX_INTERIOR_FRAGMENT_THRESHOLD = 12;

  private static int interiorFragmentThreshold(int needleLen) {
    return Math.min(
        MAX_INTERIOR_FRAGMENT_THRESHOLD, Math.max(MIN_INTERIOR_FRAGMENT_FLOOR, needleLen / 2));
  }

  private static final class DecodedPath {
    final String text;
    final int[] rawStart;
    final int[] rawEnd;

    DecodedPath(String text, int[] rawStart, int[] rawEnd) {
      this.text = text;
      this.rawStart = rawStart;
      this.rawEnd = rawEnd;
    }
  }

  private static String redactPath(String rawPath, List<String> secrets) {
    if (rawPath.isEmpty() || secrets.isEmpty()) {
      return rawPath;
    }
    List<String> needles = secretSpellings(secrets);
    @Nullable List<int[]> spans = findSpans(rawPath, needles, false);
    if (rawPath.indexOf('%') >= 0) {
      DecodedPath decoded = decodePercent(rawPath);
      @Nullable List<int[]> decodedSpans = findSpans(decoded.text, needles, false);
      if (decodedSpans != null) {
        if (spans == null) {
          spans = new ArrayList<>(decodedSpans.size());
        }
        for (int[] span : decodedSpans) {
          spans.add(new int[] {decoded.rawStart[span[0]], decoded.rawEnd[span[1] - 1]});
        }
      }
    }
    return applySpans(rawPath, spans);
  }

  private static DecodedPath decodePercent(String rawPath) {
    int len = rawPath.length();
    StringBuilder out = new StringBuilder(len);
    int[] rawStart = new int[len];
    int[] rawEnd = new int[len];
    int outLen = 0;
    byte[] utf8 = null;
    int i = 0;
    while (i < len) {
      int b = percentByte(rawPath, i);
      if (b < 0) {
        out.append(rawPath.charAt(i));
        rawStart[outLen] = i;
        rawEnd[outLen] = i + 1;
        outLen++;
        i++;
      } else if (b < 0x80) {
        out.append((char) b);
        rawStart[outLen] = i;
        rawEnd[outLen] = i + 3;
        outLen++;
        i += 3;
      } else {
        int runStart = i;
        int n = 0;
        if (utf8 == null) {
          utf8 = new byte[Math.min(len / 3 + 1, 64)];
        }
        while (i < len) {
          int next = percentByte(rawPath, i);
          if (next < 0x80) {
            break;
          }
          if (n == utf8.length) {
            utf8 = java.util.Arrays.copyOf(utf8, utf8.length * 2);
          }
          utf8[n++] = (byte) next;
          i += 3;
        }
        String chunk = new String(utf8, 0, n, StandardCharsets.UTF_8);
        for (int k = 0; k < chunk.length(); k++) {
          out.append(chunk.charAt(k));
          rawStart[outLen] = runStart;
          rawEnd[outLen] = i;
          outLen++;
        }
      }
    }
    return new DecodedPath(out.toString(), rawStart, rawEnd);
  }

  private static int percentByte(String s, int index) {
    if (index + 2 >= s.length() || s.charAt(index) != '%') {
      return -1;
    }
    int hi = hexDigit(s.charAt(index + 1));
    int lo = hexDigit(s.charAt(index + 2));
    return hi < 0 || lo < 0 ? -1 : (hi << 4) | lo;
  }

  private static int hexDigit(char c) {
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    if (c >= 'A' && c <= 'F') {
      return c - 'A' + 10;
    }
    return -1;
  }

  private static String redactSpans(String text, List<String> needles, boolean ignoreCase) {
    return applySpans(text, findSpans(text, needles, ignoreCase));
  }

  private static @Nullable List<int[]> findSpans(
      String text, List<String> needles, boolean ignoreCase) {
    int textLen = text.length();
    if (textLen == 0 || needles.isEmpty()) {
      return null;
    }
    int effectiveEnd = textLen;
    while (effectiveEnd > 0 && text.charAt(effectiveEnd - 1) == '\uFFFD') {
      effectiveEnd--;
    }
    List<int[]> spans = null;
    for (String needle : needles) {
      int needleLen = needle.length();
      if (needleLen == 0) {
        continue;
      }
      if (needleLen <= textLen) {
        int idx = indexOf(text, needle, 0, ignoreCase);
        while (idx >= 0) {
          if (spans == null) {
            spans = new ArrayList<>();
          }
          spans.add(new int[] {idx, idx + needleLen});
          idx = indexOf(text, needle, idx + 1, ignoreCase);
        }
      }
      if (needleLen >= MIN_FRAGMENT_NEEDLE_LENGTH) {
        int minInterior = interiorFragmentThreshold(needleLen);
        if (minInterior < needleLen && minInterior <= textLen) {
          String prefixSeed = needle.substring(0, minInterior);
          int idx = indexOf(text, prefixSeed, 0, ignoreCase);
          while (idx >= 0) {
            int matched = minInterior;
            while (matched < needleLen
                && idx + matched < textLen
                && charsMatch(text.charAt(idx + matched), needle.charAt(matched), ignoreCase)) {
              matched++;
            }
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {idx, idx + matched});
            idx = indexOf(text, prefixSeed, idx + 1, ignoreCase);
          }
          String suffixSeed = needle.substring(needleLen - minInterior);
          idx = indexOf(text, suffixSeed, 0, ignoreCase);
          while (idx >= 0) {
            int end = idx + minInterior;
            int start = idx;
            int matched = minInterior;
            while (matched < needleLen
                && start > 0
                && charsMatch(
                    text.charAt(start - 1), needle.charAt(needleLen - 1 - matched), ignoreCase)) {
              start--;
              matched++;
            }
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {start, end});
            idx = indexOf(text, suffixSeed, idx + 1, ignoreCase);
          }
        }
        int maxEof = Math.min(needleLen - 1, effectiveEnd);
        for (int len = maxEof; len >= MIN_EOF_FRAGMENT_LENGTH; len--) {
          int start = effectiveEnd - len;
          if (text.regionMatches(ignoreCase, start, needle, 0, len)) {
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {start, textLen});
            break;
          }
        }
      }
    }
    return spans;
  }

  private static String applySpans(String text, @Nullable List<int[]> spans) {
    if (spans == null || spans.isEmpty()) {
      return text;
    }
    int textLen = text.length();
    spans.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(b[1], a[1]));
    StringBuilder out = new StringBuilder(textLen);
    int pos = 0;
    int curStart = spans.get(0)[0];
    int curEnd = spans.get(0)[1];
    for (int i = 1; i < spans.size(); i++) {
      int[] next = spans.get(i);
      if (next[0] <= curEnd) {
        if (next[1] > curEnd) {
          curEnd = next[1];
        }
      } else {
        out.append(text, pos, curStart).append(REDACTED);
        pos = curEnd;
        curStart = next[0];
        curEnd = next[1];
      }
    }
    out.append(text, pos, curStart).append(REDACTED);
    out.append(text, curEnd, textLen);
    return out.toString();
  }

  private static boolean charsMatch(char a, char b, boolean ignoreCase) {
    if (a == b) {
      return true;
    }
    if (!ignoreCase) {
      return false;
    }
    return Character.toLowerCase(a) == Character.toLowerCase(b)
        || Character.toUpperCase(a) == Character.toUpperCase(b);
  }

  private static int indexOf(String text, String needle, int fromIndex, boolean ignoreCase) {
    if (!ignoreCase) {
      return text.indexOf(needle, fromIndex);
    }
    int max = text.length() - needle.length();
    for (int i = fromIndex; i <= max; i++) {
      if (text.regionMatches(true, i, needle, 0, needle.length())) {
        return i;
      }
    }
    return -1;
  }

  private static JsonNode redactJson(JsonNode node, List<String> secrets) {
    if (secrets.isEmpty()) {
      return node;
    }
    List<String> needles = secretSpellings(secrets);
    if (!containsSecret(node, needles)) {
      return node;
    }
    return redactJsonCopy(node, needles);
  }

  private static boolean containsSecret(JsonNode node, List<String> needles) {
    if (node.isTextual()) {
      return hasSecret(node.asText(), needles, false);
    }
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        if (hasSecret(entry.getKey(), needles, false)
            || containsSecret(entry.getValue(), needles)) {
          return true;
        }
      }
      return false;
    }
    if (node.isArray()) {
      for (JsonNode child : node) {
        if (containsSecret(child, needles)) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean hasSecret(String text, List<String> needles, boolean ignoreCase) {
    int textLen = text.length();
    if (textLen == 0 || needles.isEmpty()) {
      return false;
    }
    int effectiveEnd = textLen;
    while (effectiveEnd > 0 && text.charAt(effectiveEnd - 1) == '\uFFFD') {
      effectiveEnd--;
    }
    for (String needle : needles) {
      int needleLen = needle.length();
      if (needleLen == 0) {
        continue;
      }
      if (needleLen <= textLen && indexOf(text, needle, 0, ignoreCase) >= 0) {
        return true;
      }
      if (needleLen >= MIN_FRAGMENT_NEEDLE_LENGTH) {
        int minInterior = interiorFragmentThreshold(needleLen);
        if (minInterior < needleLen && minInterior <= textLen) {
          if (indexOf(text, needle.substring(0, minInterior), 0, ignoreCase) >= 0
              || indexOf(text, needle.substring(needleLen - minInterior), 0, ignoreCase) >= 0) {
            return true;
          }
        }
        int maxEof = Math.min(needleLen - 1, effectiveEnd);
        for (int len = maxEof; len >= MIN_EOF_FRAGMENT_LENGTH; len--) {
          if (text.regionMatches(ignoreCase, effectiveEnd - len, needle, 0, len)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static JsonNode redactJsonCopy(JsonNode node, List<String> needles) {
    if (node.isTextual()) {
      return Json.nodes().textNode(redactSpans(node.asText(), needles, false));
    }
    if (node.isObject()) {
      ObjectNode out = Json.nodes().objectNode();
      // Reserve every safe key name first, so a redacted key never overwrites one.
      Set<String> taken = new HashSet<>();
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        String key = entry.getKey();
        if (!hasSecret(key, needles, false)) {
          taken.add(key);
        }
      }
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        String key = entry.getKey();
        String shown = key;
        if (hasSecret(key, needles, false)) {
          String base = redactSpans(key, needles, false);
          shown = base;
          int suffix = 2;
          while (taken.contains(shown)) {
            shown = base + suffix;
            suffix++;
          }
          taken.add(shown);
        }
        out.set(shown, redactJsonCopy(entry.getValue(), needles));
      }
      return out;
    }
    if (node.isArray()) {
      com.fasterxml.jackson.databind.node.ArrayNode out = Json.nodes().arrayNode();
      for (JsonNode child : node) {
        out.add(redactJsonCopy(child, needles));
      }
      return out;
    }
    return node;
  }

  private static Headers redactHeaders(Headers headers, List<String> secrets) {
    if (secrets.isEmpty()) {
      return headers;
    }
    List<String> needles = secretSpellings(secrets);
    boolean needsRedaction = false;
    for (Map.Entry<String, List<String>> entry : headers.map().entrySet()) {
      if (hasSecret(entry.getKey(), needles, true)) {
        needsRedaction = true;
        break;
      }
      for (String value : entry.getValue()) {
        if (hasSecret(value, needles, false)) {
          needsRedaction = true;
          break;
        }
      }
      if (needsRedaction) {
        break;
      }
    }
    if (!needsRedaction) {
      return headers;
    }
    Map<String, List<String>> clean = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    headers
        .map()
        .forEach(
            (name, values) -> {
              String cleanName = redactSpans(name, needles, true);
              List<String> target = clean.computeIfAbsent(cleanName, k -> new ArrayList<>());
              for (String value : values) {
                target.add(redactSpans(value, needles, false));
              }
            });
    return Headers.of(clean);
  }

  /** Retry decisions (DESIGN 7). */
  static final class RetryPolicy {
    private RetryPolicy() {}

    /** True when the request certainly did not reach the server. */
    static boolean failedBeforeSending(Throwable cause) {
      for (Throwable t = cause; t != null; t = t.getCause()) {
        if (t instanceof HttpConnectTimeoutException
            || t instanceof ConnectException
            || t instanceof UnknownHostException
            || t instanceof NoRouteToHostException
            || t instanceof UnresolvedAddressException
            || t instanceof SSLHandshakeException) {
          return true;
        }
      }
      return false;
    }

    /**
     * 408, 429 and 5xx when the request is safe to repeat (idempotent method, or a POST or PATCH
     * with an {@code Idempotency-Key}); only 429 otherwise.
     */
    static boolean retryableStatus(int status, boolean idempotent) {
      if (status == 429) {
        return true;
      }
      return idempotent && (status == 408 || status >= 500);
    }

    /**
     * The wait before retry number {@code retry + 1}: {@code Retry-After} when valid (capped at 60
     * s), otherwise exponential backoff from 0.5 s with full jitter, capped at 8 s.
     */
    static Duration delay(
        int retry, Optional<String> retryAfter, double jitter, ZonedDateTime now) {
      Optional<Duration> fromHeader = retryAfter.flatMap(value -> parseRetryAfter(value, now));
      if (fromHeader.isPresent()) {
        Duration d = fromHeader.get();
        return d.compareTo(MAX_RETRY_AFTER) > 0 ? MAX_RETRY_AFTER : d;
      }
      double ceiling =
          Math.min(
              (double) MAX_BACKOFF.toMillis(),
              (double) INITIAL_BACKOFF.toMillis() * Math.pow(2, Math.min(retry, 20)));
      return Duration.ofMillis((long) (ceiling * jitter));
    }

    static Optional<Duration> parseRetryAfter(String value, ZonedDateTime now) {
      String v = value.trim();
      try {
        double seconds = Double.parseDouble(v);
        if (seconds >= 0 && !Double.isInfinite(seconds) && !Double.isNaN(seconds)) {
          return Optional.of(Duration.ofMillis((long) (seconds * 1000)));
        }
        return Optional.empty();
      } catch (NumberFormatException e) {
        // Not seconds; maybe an HTTP date.
      }
      try {
        ZonedDateTime at = ZonedDateTime.parse(v, DateTimeFormatter.RFC_1123_DATE_TIME);
        Duration d = Duration.between(now, at);
        return Optional.of(d.isNegative() ? Duration.ZERO : d);
      } catch (DateTimeParseException e) {
        return Optional.empty();
      }
    }
  }

  /** Paths, query strings and origins. */
  static final class Paths {
    private Paths() {}

    static String expand(ApiRequest request, RequestOptions ro, ClientOptions options) {
      Map<String, String> values = new LinkedHashMap<>(request.pathParams);
      if (request.applicationScoped) {
        Optional<String> org = ro.organizationId().or(options::organizationId);
        Optional<String> app = ro.applicationId().or(options::applicationId);
        if (org.isEmpty() || app.isEmpty()) {
          throw new ConfigurationException(
              request.describe()
                  + " is application scoped: set organizationId and applicationId on the client"
                  + " (or DIDIT_ORGANIZATION_ID and DIDIT_APPLICATION_ID)");
        }
        values.put("organization_id", org.get());
        values.put("application_id", app.get());
      }
      StringBuilder out = new StringBuilder();
      String template = request.pathTemplate;
      int i = 0;
      while (i < template.length()) {
        int open = template.indexOf('{', i);
        if (open < 0) {
          out.append(template, i, template.length());
          break;
        }
        int close = template.indexOf('}', open);
        out.append(template, i, open);
        String name = template.substring(open + 1, close);
        String value = values.get(name);
        if (value == null) {
          throw new ConfigurationException("Missing path parameter '" + name + "'");
        }
        out.append(segment(name, value));
        i = close + 1;
      }
      return out.toString();
    }

    static String segment(String name, String value) {
      if (value.isEmpty() || value.equals(".") || value.equals("..")) {
        throw new ConfigurationException(
            "Path parameter '" + name + "' must not be empty, '.' or '..'");
      }
      return encode(value);
    }

    private static final char[] HEX_UPPER = "0123456789ABCDEF".toCharArray();

    private static boolean isUnreserved(int c) {
      return (c >= 'a' && c <= 'z')
          || (c >= 'A' && c <= 'Z')
          || (c >= '0' && c <= '9')
          || c == '-'
          || c == '.'
          || c == '_'
          || c == '~';
    }

    static String encode(String value) {
      boolean allUnreserved = true;
      for (int i = 0; i < value.length(); i++) {
        if (!isUnreserved(value.charAt(i))) {
          allUnreserved = false;
          break;
        }
      }
      if (allUnreserved) {
        return value;
      }
      byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
      StringBuilder out = new StringBuilder(bytes.length + 12);
      for (byte b : bytes) {
        int c = b & 0xff;
        if (isUnreserved(c)) {
          out.append((char) c);
        } else {
          out.append('%').append(HEX_UPPER[(c >>> 4) & 0x0f]).append(HEX_UPPER[c & 0x0f]);
        }
      }
      return out.toString();
    }

    static String queryString(List<String[]> query) {
      if (query.isEmpty()) {
        return "";
      }
      StringBuilder out = new StringBuilder("?");
      for (String[] pair : query) {
        if (out.length() > 1) {
          out.append('&');
        }
        out.append(encode(pair[0])).append('=').append(encode(pair[1]));
      }
      return out.toString();
    }

    /**
     * Resolves a next-page link against the base URL. The link must point to the same host and
     * port; the base scheme is kept, so a plain-http link from a proxy never downgrades the call.
     */
    static URI sameOrigin(URI base, URI link) {
      URI resolved = base.resolve(link);
      String host = resolved.getHost();
      if (host == null
          || !host.equalsIgnoreCase(base.getHost())
          || (port(resolved) != port(base) && !(isDefault(resolved) && isDefault(base)))) {
        String targetOrigin =
            resolved.getScheme()
                + "://"
                + (host == null ? "" : host)
                + (resolved.getPort() == -1 ? "" : ":" + resolved.getPort());
        throw new UnexpectedResponseException(
            "Refusing to follow a next page link to another origin: " + targetOrigin);
      }
      String query = resolved.getRawQuery();
      return URI.create(
          base.getScheme()
              + "://"
              + base.getRawAuthority()
              + resolved.getRawPath()
              + (query == null ? "" : "?" + query));
    }

    private static int port(URI uri) {
      if (uri.getPort() != -1) {
        return uri.getPort();
      }
      return "http".equalsIgnoreCase(uri.getScheme()) ? 80 : 443;
    }

    private static boolean isDefault(URI uri) {
      return uri.getPort() == -1;
    }
  }
}
