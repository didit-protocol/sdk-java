package me.didit.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import me.didit.errors.ApiConnectionException;
import me.didit.errors.ApiStatusException;
import me.didit.errors.ApiTimeoutException;
import me.didit.errors.AuthenticationException;
import me.didit.errors.BadRequestException;
import me.didit.errors.ConfigurationException;
import me.didit.errors.ConflictException;
import me.didit.errors.DiditException;
import me.didit.errors.InternalServerException;
import me.didit.errors.NotFoundException;
import me.didit.errors.PermissionDeniedException;
import me.didit.errors.RateLimitException;
import me.didit.errors.UnexpectedResponseException;
import me.didit.errors.UnprocessableEntityException;
import me.didit.testing.MockTransport;
import me.didit.testing.RecordedRequest;
import me.didit.testing.TestJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class ApiClientTest {
  private final MockTransport transport = new MockTransport();
  private final List<Duration> delays = new ArrayList<>();

  private ClientOptions.Builder options() {
    return ClientOptions.builder()
        .apiKey("test-api-key")
        .organizationId("org-1")
        .applicationId("app-1")
        .environment(name -> null)
        .transport(transport)
        .scheduler(
            delay -> {
              delays.add(delay);
              Executor now = Runnable::run;
              return now;
            });
  }

  private ApiClient client() {
    return new ApiClient(options().build());
  }

  private static final ResponseHandler<JsonNode> JSON = Responses.jsonNode();

  private static ApiRequest get(String path) {
    return ApiRequest.builder("GET", path).build();
  }

  @Test
  void sendsTheStandardHeaders() {
    transport.respond(200, "{\"ok\":true}");
    RawResponse<JsonNode> raw = client().execute(get("/v3/x/"), RequestOptions.none(), JSON);
    RecordedRequest r = transport.only();
    assertEquals("test-api-key", r.header("x-api-key"));
    assertEquals("application/json", r.header("Accept"));
    assertTrue(
        r.header("User-Agent").matches("didit-java/\\d+\\.\\d+\\.\\d+.* \\(Java [^;]+; [^)]+\\)"),
        r.header("User-Agent"));
    assertEquals("java/" + Version.VERSION, r.header("X-Didit-Client"));
    assertNull(r.header("Content-Type"));
    assertEquals("https://verification.didit.me/v3/x/", r.uri().toString());
    assertEquals(200, raw.statusCode());
    assertTrue(raw.data().get("ok").asBoolean());
    assertTrue(raw.toString().contains("200"));
  }

  @Test
  void requestOptionsOverrideTheClient() {
    transport.respond(200, "{}");
    ApiClient client =
        new ApiClient(options().defaultHeader("X-Team", "a").defaultHeader("X-Other", "1").build());
    client.execute(
        ApiRequest.builder(
                "POST", "/v3/organization/{organization_id}/application/{application_id}/x/")
            .applicationScoped()
            .build(),
        RequestOptions.builder()
            .apiKey("other-key")
            .organizationId("org-2")
            .applicationId("app-2")
            .header("x-team", "b")
            .idempotencyKey("idem-1")
            .queryParam("debug", "1")
            .timeout(Duration.ofSeconds(5))
            .maxRetries(0)
            .build(),
        JSON);
    RecordedRequest r = transport.only();
    assertEquals("other-key", r.header("x-api-key"));
    assertEquals("/v3/organization/org-2/application/app-2/x/", r.path());
    assertEquals("b", r.header("X-Team"));
    assertEquals("1", r.header("X-Other"));
    assertEquals("idem-1", r.header("Idempotency-Key"));
    assertEquals(Map.of("debug", List.of("1")), r.query());
    assertEquals(Duration.ofSeconds(5), r.raw().timeout());
  }

  @Test
  void configurationErrorsHappenBeforeSending() {
    ApiClient noKey = new ApiClient(options().environment(n -> null).build().toBuilder().build());
    ClientOptions withoutKey =
        ClientOptions.builder().environment(name -> null).transport(transport).build();
    ConfigurationException e =
        assertThrows(
            ConfigurationException.class,
            () -> new ApiClient(withoutKey).execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(e.getMessage().contains("DIDIT_API_KEY"));
    assertThrows(
        ConfigurationException.class,
        () ->
            new ApiClient(withoutKey)
                .execute(
                    ApiRequest.builder(
                            "GET",
                            "/v3/organization/{organization_id}/application/{application_id}/x/")
                        .auth(ApiRequest.Auth.NONE)
                        .applicationScoped()
                        .build(),
                    RequestOptions.none(),
                    JSON));
    assertThrows(
        ConfigurationException.class,
        () ->
            new ApiClient(withoutKey)
                .execute(
                    ApiRequest.builder("GET", "/x/")
                        .account()
                        .auth(ApiRequest.Auth.ACCOUNT_TOKEN)
                        .build(),
                    RequestOptions.none(),
                    JSON));
    for (String bad : new String[] {"", ".", ".."}) {
      assertThrows(
          ConfigurationException.class,
          () ->
              noKey.execute(
                  ApiRequest.builder("GET", "/v3/session/{id}/").pathParam("id", bad).build(),
                  RequestOptions.none(),
                  JSON));
    }
    assertThrows(
        ConfigurationException.class,
        () ->
            noKey.execute(
                ApiRequest.builder("GET", "/v3/session/{id}/").build(),
                RequestOptions.none(),
                JSON));
    assertEquals(0, transport.requests().size());
  }

  @Test
  void pathParametersAreEncodedAsOneSegment() {
    transport.respond(200, "{}");
    client()
        .execute(
            ApiRequest.builder("GET", "/v3/session/{id}/x/").pathParam("id", "a/b c?é").build(),
            RequestOptions.none(),
            JSON);
    assertEquals("/v3/session/a%2Fb%20c%3F%C3%A9/x/", transport.only().uri().getRawPath());
  }

  @Test
  void queryAndHeaderFieldsComeFromTheParameters() {
    transport.respond(200, "{}");
    Pet params =
        Pet.builder()
            .name("Rex")
            .age(3)
            .tags(List.of("a", "b"))
            .nickname(null)
            .extra(Map.of("k", 1.5))
            .build();
    client()
        .execute(
            ApiRequest.builder("PATCH", "/v3/pets/")
                .params(params)
                .queryFields("tags", "nickname")
                .queryField("years", "age")
                .headerField("X-Pet-Name", "name")
                .body(ApiRequest.BodyEncoding.JSON)
                .build(),
            RequestOptions.none(),
            JSON);
    RecordedRequest r = transport.only();
    assertEquals(Map.of("tags", List.of("a", "b"), "years", List.of("3")), r.query());
    assertEquals("Rex", r.header("X-Pet-Name"));
    assertEquals("application/json", r.header("Content-Type"));
    TestJson.assertJsonEquals("{\"extra\":{\"k\":1.5}}", r.body());
  }

  @Test
  void multipartBodies() {
    transport.respond(200, "{}").respond(200, "{}");
    Pet params =
        Pet.builder()
            .name("Rex")
            .age(3)
            .tags(List.of("a", "b"))
            .nickname(null)
            .extra(Map.of("k", List.of(Map.of("x", true))))
            .kind(Pet.Kind.DOG)
            .photo(FileUpload.of(new byte[] {1, 2, 3}, "rex.jpg"))
            .build();
    ApiRequest request =
        ApiRequest.builder("POST", "/v3/pets/")
            .params(params)
            .body(ApiRequest.BodyEncoding.JSON_OR_MULTIPART)
            .build();
    client().execute(request, RequestOptions.none(), JSON);
    RecordedRequest r = transport.requests().get(0);
    assertTrue(r.header("Content-Type").startsWith("multipart/form-data; boundary=didit-"));
    assertEquals(
        Map.of(
            "name", List.of("Rex"),
            "age", List.of("3"),
            "tags", List.of("a", "b"),
            "extra", List.of("{\"k\":[{\"x\":true}]}"),
            "kind", List.of("dog")),
        r.multipartFields());
    assertEquals(Map.of("photo", List.of("rex.jpg")), r.multipartFiles());
    RecordedRequest.Part photo =
        r.parts().stream().filter(p -> p.fileName != null).findFirst().orElseThrow();
    assertEquals("image/jpeg", photo.contentType);
    // Without a file, the same operation sends JSON.
    client()
        .execute(
            ApiRequest.builder("POST", "/v3/pets/")
                .params(Pet.builder().name("Rex").build())
                .body(ApiRequest.BodyEncoding.JSON_OR_MULTIPART)
                .build(),
            RequestOptions.none(),
            JSON);
    assertEquals("application/json", transport.requests().get(1).header("Content-Type"));
  }

  @Test
  void accountOperationsUseTheAccountTokenAndNeverTheApiKey() {
    transport.respond(200, "[]");
    ApiClient client = new ApiClient(options().accountToken("acct-1").build());
    client.execute(
        ApiRequest.builder("GET", "/organizations/me/")
            .account()
            .auth(ApiRequest.Auth.ACCOUNT_TOKEN)
            .build(),
        RequestOptions.none(),
        JSON);
    RecordedRequest r = transport.only();
    assertEquals("https://apx.didit.me/auth/v2/organizations/me/", r.uri().toString());
    assertEquals("Bearer acct-1", r.header("Authorization"));
    assertNull(r.header("x-api-key"));
    transport.respond(200, "{}");
    client.execute(
        ApiRequest.builder("POST", "/programmatic/login/")
            .account()
            .auth(ApiRequest.Auth.NONE)
            .build(),
        RequestOptions.builder().accountToken("ignored").build(),
        JSON);
    RecordedRequest login = transport.requests().get(1);
    assertNull(login.header("Authorization"));
    assertNull(login.header("x-api-key"));
  }

  @ParameterizedTest
  @CsvSource({
    "400,BadRequestException",
    "401,AuthenticationException",
    "403,PermissionDeniedException",
    "404,NotFoundException",
    "409,ConflictException",
    "422,UnprocessableEntityException",
    "429,RateLimitException",
    "500,InternalServerException",
    "503,InternalServerException",
    "418,ApiStatusException"
  })
  void statusErrors(int status, String type) {
    for (int i = 0; i < 3; i++) {
      transport.respond(
          status,
          Map.of("Content-Type", "application/json", "X-Request-Id", "req-9"),
          "{\"detail\":\"Nope\"}");
    }
    ApiStatusException e =
        assertThrows(
            ApiStatusException.class,
            () ->
                client()
                    .execute(
                        ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON));
    assertEquals(type, e.getClass().getSimpleName());
    assertEquals(status, e.statusCode());
    assertEquals("Nope", e.body().orElseThrow().get("detail").asText());
    assertEquals("req-9", e.requestId().orElseThrow());
    assertEquals("req-9", e.headers().requestId().orElseThrow());
    assertTrue(e.getMessage().contains("POST /v3/x/"));
    assertTrue(e.getMessage().contains("Nope"));
    assertTrue(e.getMessage().contains("req-9"));
    assertFalse(e.getMessage().contains("test-api-key"));
  }

  @Test
  void errorBodiesThatAreNotJson() {
    transport.respond(404, Map.of("Content-Type", "text/html"), "<h1>" + "x".repeat(400) + "</h1>");
    NotFoundException e =
        assertThrows(
            NotFoundException.class,
            () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(e.body().orElseThrow().isTextual());
    assertTrue(e.body().orElseThrow().asText().startsWith("<h1>"));
    assertTrue(e.getMessage().endsWith("..."));
    transport.respond(400, Map.of(), "");
    BadRequestException empty =
        assertThrows(
            BadRequestException.class,
            () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(empty.body().isEmpty());
    assertTrue(empty.requestId().isEmpty());
    transport.respond(422, "{\"field\":[\"bad\"]}");
    UnprocessableEntityException fields =
        assertThrows(
            UnprocessableEntityException.class,
            () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(fields.getMessage().contains("field"));
  }

  @Test
  void redactsEchoedCredentialsFromErrorBodiesHeadersAndTransportFailures() {
    String key = "test-api-key-" + "0".repeat(12);
    String keyPrefix = key.substring(0, key.length() - 3);
    String tok = "test-account-token-" + "0".repeat(12);
    String tokPrefix = tok.substring(0, tok.length() - 3);
    ApiClient c = new ApiClient(options().apiKey(key).accountToken(tok).maxRetries(0).build());

    transport.respond(
        401,
        Map.of("Content-Type", "application/json", "X-Request-Id", "req-" + key),
        "{\"errors\":[\"" + key + "\"],\"echo_" + tok + "\":1}");
    ApiStatusException statusEx =
        assertThrows(
            ApiStatusException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertFalse(statusEx.getMessage().contains(key));
    assertFalse(statusEx.getMessage().contains(tok));
    assertFalse(statusEx.body().orElseThrow().toString().contains(key));
    assertFalse(statusEx.body().orElseThrow().toString().contains(tok));
    assertEquals("req-[REDACTED]", statusEx.requestId().orElseThrow());

    // Non-JSON/malformed/trailing-token bodies redact echoed credentials AND cut-mid-key fragments
    // (including across the 300-char message truncation cap) while preserving unrelated upstream
    // diagnostics.
    String slashKey = "test-api/key-" + "0".repeat(10);
    String slashKeyPrefix = slashKey.substring(0, slashKey.length() - 3);
    String slashKeyEscapedPrefix =
        slashKey.replace("/", "\\/").substring(0, slashKey.replace("/", "\\/").length() - 3);
    ApiClient slashClient =
        new ApiClient(options().apiKey(slashKey).accountToken(tok).maxRetries(0).build());
    for (String nonJsonBody :
        List.of(
            "{\"detail\":\"upstream rejected credential " + slashKey,
            "{\"detail\":\"upstream rejected credential " + slashKeyPrefix,
            "{\"detail\":\"upstream rejected credential " + slashKey.substring(0, 8),
            "<html>502 Bad Gateway: " + slashKey + " " + tok + "</html>",
            "<html>502 Bad Gateway: " + slashKeyPrefix + " " + tokPrefix + "</html>",
            "<html>502 Bad Gateway: " + slashKey.replace("/", "\\/") + "</html>",
            "<html>502 Bad Gateway: " + slashKeyEscapedPrefix + "</html>",
            "<html>502 Bad Gateway: " + "a".repeat(295) + slashKey + "</html>",
            "{\"detail\":\"ok\"}{\"leak\":\"" + slashKey + "\"}",
            "{\"detail\":\"ok\"}{\"leak\":\"" + slashKeyPrefix + "\"}")) {
      transport.respond(502, Map.of("Content-Type", "text/html"), nonJsonBody);
      ApiStatusException nonJsonEx =
          assertThrows(
              ApiStatusException.class,
              () -> slashClient.execute(get("/v3/x/"), RequestOptions.none(), JSON));
      String bodyText = nonJsonEx.body().orElseThrow().asText();
      assertFalse(bodyText.contains(slashKey), bodyText);
      assertFalse(bodyText.contains(slashKeyPrefix), bodyText);
      assertFalse(bodyText.contains(slashKey.substring(0, 8)), bodyText);
      assertFalse(bodyText.contains(slashKey.replace("/", "\\/")), bodyText);
      assertFalse(bodyText.contains(slashKeyEscapedPrefix), bodyText);
      assertFalse(bodyText.contains(tok), bodyText);
      assertFalse(bodyText.contains(tokPrefix), bodyText);
      assertFalse(nonJsonEx.getMessage().contains(slashKey), nonJsonEx.getMessage());
      assertFalse(nonJsonEx.getMessage().contains(slashKeyPrefix), nonJsonEx.getMessage());
      assertFalse(nonJsonEx.getMessage().contains(tok), nonJsonEx.getMessage());
      assertFalse(nonJsonEx.getMessage().contains(tokPrefix), nonJsonEx.getMessage());
      assertTrue(bodyText.contains("[REDACTED]"), bodyText);
      if (nonJsonBody.contains("502 Bad Gateway")) {
        assertTrue(bodyText.contains("502 Bad Gateway"), bodyText);
      }
      if (nonJsonBody.contains("upstream rejected")) {
        assertTrue(bodyText.contains("upstream rejected"), bodyText);
      }
    }

    // Valid JSON echoing a truncated key prefix also redacts the fragment while preserving detail.
    transport.respond(
        401,
        Map.of("Content-Type", "application/json"),
        "{\"detail\":\"invalid key " + keyPrefix + "\"}");
    ApiStatusException truncatedJsonEx =
        assertThrows(
            ApiStatusException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertEquals(
        "invalid key [REDACTED]", truncatedJsonEx.body().orElseThrow().get("detail").asText());
    assertFalse(truncatedJsonEx.getMessage().contains(keyPrefix), truncatedJsonEx.getMessage());

    transport.fail(new IOException("proxy denied x-api-key=" + keyPrefix + " token=" + tokPrefix));
    ApiConnectionException connEx =
        assertThrows(
            ApiConnectionException.class,
            () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    for (Throwable t = connEx; t != null; t = t.getCause()) {
      String text = t.toString();
      assertFalse(text.contains(key), text);
      assertFalse(text.contains(keyPrefix), text);
      assertFalse(text.contains(tok), text);
      assertFalse(text.contains(tokPrefix), text);
    }

    transport.fail(new HttpTimeoutException("timed out sending x-api-key=" + keyPrefix));
    ApiTimeoutException timeoutEx =
        assertThrows(
            ApiTimeoutException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    for (Throwable t = timeoutEx; t != null; t = t.getCause()) {
      String text = t.toString();
      assertFalse(text.contains(key), text);
      assertFalse(text.contains(keyPrefix), text);
    }

    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() throws IOException {
                        throw new IOException("stream reset after " + keyPrefix);
                      }
                    })));
    ApiConnectionException readEx =
        assertThrows(
            ApiConnectionException.class,
            () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    for (Throwable t = readEx; t != null; t = t.getCause()) {
      String text = t.toString();
      assertFalse(text.contains(key), text);
      assertFalse(text.contains(keyPrefix), text);
    }
  }

  @Test
  void redactsCredentialsOverriddenInDefaultAndRequestHeaders() {
    String defaultOverrideKey = "default-hdr-key-" + "1".repeat(10);
    String requestOverrideKey = "request-hdr-key-" + "2".repeat(10);
    String bearerOverrideTok = "bearer-hdr-tok-" + "3".repeat(10);

    // Default header overrides x-api-key case-insensitively.
    ApiClient defaultHdrClient =
        new ApiClient(
            options().defaultHeader("X-Api-Key", defaultOverrideKey).maxRetries(0).build());
    transport.respond(
        401,
        Map.of("Content-Type", "application/json", "X-Request-Id", "req-" + defaultOverrideKey),
        "{\"detail\":\"rejected " + defaultOverrideKey + "\"}");
    ApiStatusException ex1 =
        assertThrows(
            ApiStatusException.class,
            () -> defaultHdrClient.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertFalse(ex1.getMessage().contains(defaultOverrideKey));
    assertFalse(ex1.body().orElseThrow().toString().contains(defaultOverrideKey));
    assertEquals("req-[REDACTED]", ex1.requestId().orElseThrow());

    // Per-request headers override both X-API-KEY and Authorization (Bearer token without scheme).
    ApiClient unauthBase =
        new ApiClient(
            ClientOptions.builder()
                .environment(name -> null)
                .maxRetries(0)
                .transport(transport)
                .build());
    transport.respond(
        401,
        Map.of("Content-Type", "application/json", "X-Request-Id", "req-" + bearerOverrideTok),
        "{\"detail\":\"bad " + requestOverrideKey + " and " + bearerOverrideTok + "\"}");
    ApiStatusException ex2 =
        assertThrows(
            ApiStatusException.class,
            () ->
                unauthBase.execute(
                    ApiRequest.builder("GET", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.builder()
                        .header("X-API-KEY", requestOverrideKey)
                        .header("authorization", "Bearer " + bearerOverrideTok)
                        .build(),
                    JSON));
    assertFalse(ex2.getMessage().contains(requestOverrideKey));
    assertFalse(ex2.getMessage().contains(bearerOverrideTok));
    assertFalse(ex2.body().orElseThrow().toString().contains(requestOverrideKey));
    assertFalse(ex2.body().orElseThrow().toString().contains(bearerOverrideTok));
    assertEquals("req-[REDACTED]", ex2.requestId().orElseThrow());

    // Bare Authorization and Proxy-Authorization tokens with trailing/leading whitespace must still
    // be redacted (trailing space must not be treated as a scheme separator).
    String bareAuthTok = "bare-auth-tok-" + "4".repeat(10);
    String bareProxyTok = "bare-proxy-tok-" + "5".repeat(10);
    transport.respond(
        401,
        Map.of("Content-Type", "application/json", "X-Request-Id", "req-" + bareAuthTok),
        "{\"detail\":\"rejected " + bareAuthTok + " via " + bareProxyTok + "\"}");
    ApiStatusException ex3 =
        assertThrows(
            ApiStatusException.class,
            () ->
                unauthBase.execute(
                    ApiRequest.builder("GET", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.builder()
                        .header("Authorization", bareAuthTok + " ")
                        .header("Proxy-Authorization", "  " + bareProxyTok + "\t ")
                        .build(),
                    JSON));
    assertFalse(ex3.getMessage().contains(bareAuthTok), ex3.getMessage());
    assertFalse(ex3.getMessage().contains(bareProxyTok), ex3.getMessage());
    assertFalse(ex3.body().orElseThrow().toString().contains(bareAuthTok));
    assertFalse(ex3.body().orElseThrow().toString().contains(bareProxyTok));
    assertEquals("req-[REDACTED]", ex3.requestId().orElseThrow());

    // A default Authorization header containing only the scheme name plus trailing whitespace must
    // not turn the word "Bearer" into a secret.
    ApiClient schemeOnlyClient =
        new ApiClient(
            ClientOptions.builder()
                .environment(name -> null)
                .defaultHeader("Authorization", "Bearer ")
                .maxRetries(0)
                .transport(transport)
                .build());
    transport.respond(
        401, Map.of("Content-Type", "application/json"), "{\"detail\":\"Bearer token required\"}");
    ApiStatusException ex4 =
        assertThrows(
            ApiStatusException.class,
            () ->
                schemeOnlyClient.execute(
                    ApiRequest.builder("GET", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.none(),
                    JSON));
    assertEquals("Bearer token required", ex4.body().orElseThrow().get("detail").asText());
  }

  @Test
  void sanitizesUncheckedTransportFailuresAndTransportSuppliedDiditExceptions() {
    // Real JDK HTTP builder throws IllegalArgumentException containing a newline-bearing API key.
    String newlineKey = "newline-key-" + "4".repeat(8) + "\ninjected";
    ApiClient jdkClient =
        new ApiClient(
            ClientOptions.builder()
                .baseUrl("http://127.0.0.1:1")
                .environment(name -> null)
                .maxRetries(2)
                .build());
    ApiConnectionException jdkEx =
        assertThrows(
            ApiConnectionException.class,
            () ->
                jdkClient.execute(
                    get("/v3/x/"), RequestOptions.builder().apiKey(newlineKey).build(), JSON));
    String jdkTrace = stackTraceOf(jdkEx);
    assertFalse(jdkTrace.contains("newline-key"), jdkTrace);
    assertFalse(jdkTrace.contains("injected"), jdkTrace);

    // Custom transport throwing unchecked RuntimeException and DiditException subclasses.
    String key = "transport-err-key-" + "5".repeat(8);
    ApiClient c = new ApiClient(options().apiKey(key).maxRetries(2).build());
    List<RuntimeException> failures =
        List.of(
            new IllegalArgumentException("invalid header: " + key),
            new DiditException(
                "didit error with " + key, new IllegalStateException("inner " + key)),
            new ApiConnectionException("conn " + key, new IOException("cause " + key)),
            new ApiTimeoutException("timeout " + key, new HttpTimeoutException("inner " + key)));
    for (RuntimeException thrown : failures) {
      transport.answer(
          r -> {
            throw thrown;
          });
      DiditException caught =
          assertThrows(
              DiditException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
      if (thrown instanceof ApiTimeoutException) {
        assertInstanceOf(ApiTimeoutException.class, caught);
      } else {
        assertInstanceOf(ApiConnectionException.class, caught);
      }
      String trace = stackTraceOf(caught);
      assertFalse(trace.contains(key), trace);
    }

    // Transport-supplied ApiStatusException subtypes must preserve their HTTP status, subtype,
    // and Retry-After header while sanitizing echoed credentials from body, headers, and message.
    transport.answer(
        r ->
            CompletableFuture.failedFuture(
                new RateLimitException(
                    "raw 429 message leaking " + key,
                    TestJson.parse("{\"detail\":\"rate limited " + key + "\"}"),
                    Headers.of(
                        Map.of(
                            "Retry-After",
                            List.of("45"),
                            "X-Request-Id",
                            List.of("req-" + key))))));
    RateLimitException rateEx =
        assertThrows(
            RateLimitException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertEquals(429, rateEx.statusCode());
    assertEquals("45", rateEx.headers().firstValue("Retry-After").orElseThrow());
    assertEquals("req-[REDACTED]", rateEx.requestId().orElseThrow());
    assertEquals("rate limited [REDACTED]", rateEx.body().orElseThrow().get("detail").asText());
    assertFalse(stackTraceOf(rateEx).contains(key), stackTraceOf(rateEx));

    transport.answer(
        r -> {
          throw new BadRequestException("message-only leak " + key, null, Headers.empty());
        });
    BadRequestException badReqEx =
        assertThrows(
            BadRequestException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertEquals(400, badReqEx.statusCode());
    assertFalse(stackTraceOf(badReqEx).contains(key), stackTraceOf(badReqEx));

    // Unchecked exceptions thrown by a transport InputStream on 2xx or non-2xx responses must
    // complete the future without exposing credentials.
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        throw new java.io.UncheckedIOException(
                            new IOException("200 stream exploded with " + key));
                      }
                    })));
    ApiConnectionException unchecked200 =
        assertThrows(
            ApiConnectionException.class,
            () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertFalse(stackTraceOf(unchecked200).contains(key), stackTraceOf(unchecked200));

    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    400,
                    Headers.of(Map.of("X-Request-Id", List.of("req-" + key))),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        throw new java.io.UncheckedIOException(
                            new IOException("400 stream exploded with " + key));
                      }
                    })));
    BadRequestException unchecked400 =
        assertThrows(
            BadRequestException.class, () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(unchecked400.body().isEmpty());
    assertEquals("req-[REDACTED]", unchecked400.requestId().orElseThrow());
    assertFalse(stackTraceOf(unchecked400).contains(key), stackTraceOf(unchecked400));

    // Unchecked close() failure on a retryable 503 response must not stall the future.
    transport
        .answer(
            r ->
                CompletableFuture.completedFuture(
                    new TransportResponse(
                        503,
                        Headers.empty(),
                        new java.io.InputStream() {
                          @Override
                          public int read() {
                            return -1;
                          }

                          @Override
                          public void close() {
                            throw new java.io.UncheckedIOException(
                                new IOException("close exploded with " + key));
                          }
                        })))
        .respond(200, "{\"ok\":true}");
    assertTrue(c.execute(get("/v3/x/"), RequestOptions.none(), JSON).data().get("ok").asBoolean());
  }

  @Test
  void streamingBinaryDownloadSanitizesReadAndCloseFailuresWithoutBuffering() throws Exception {
    String key = "stream-pdf-key-" + "1".repeat(8);
    ApiClient c = new ApiClient(options().apiKey(key).maxRetries(0).build());
    ApiRequest pdfReq =
        ApiRequest.builder("GET", "/v3/session/{id}/generate-pdf/")
            .pathParam("id", "s-1")
            .accept("application/pdf")
            .build();

    // 1. Streaming does not buffer: future completes before a single byte is read, and reading via
    // bytes() after completion sanitizes UncheckedIOException (including suppressed close errors).
    java.util.concurrent.atomic.AtomicInteger readCalls =
        new java.util.concurrent.atomic.AtomicInteger();
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.of(Map.of("Content-Type", List.of("application/pdf"))),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        readCalls.incrementAndGet();
                        throw new java.io.UncheckedIOException(
                            new IOException("pdf read failed " + key));
                      }

                      @Override
                      public void close() {
                        throw new java.io.UncheckedIOException(
                            new IOException("pdf close suppressed " + key));
                      }
                    })));
    CompletableFuture<RawResponse<BinaryResponse>> future =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary());
    BinaryResponse failingRead = future.get().data();
    assertEquals(0, readCalls.get(), "Streaming download must not buffer before consumption");
    java.io.UncheckedIOException bytesEx =
        assertThrows(java.io.UncheckedIOException.class, failingRead::bytes);
    assertTrue(readCalls.get() > 0);
    String bytesTrace = stackTraceOf(bytesEx);
    assertFalse(bytesTrace.contains(key), bytesTrace);
    assertFalse(bytesTrace.contains("pdf read failed"), bytesTrace);
    assertFalse(bytesTrace.contains("pdf close suppressed"), bytesTrace);

    // 2. Unchecked close() failure after a clean EOF on bytes() is also sanitized.
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        return -1;
                      }

                      @Override
                      public void close() {
                        throw new java.io.UncheckedIOException(
                            new IOException("pdf close only " + key));
                      }
                    })));
    BinaryResponse failingCloseOnBytes =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary()).get().data();
    java.io.UncheckedIOException closeBytesEx =
        assertThrows(java.io.UncheckedIOException.class, failingCloseOnBytes::bytes);
    assertFalse(stackTraceOf(closeBytesEx).contains(key), stackTraceOf(closeBytesEx));

    // 3. BinaryResponse.close() must not leak an UncheckedIOException from the transport stream.
    java.util.concurrent.atomic.AtomicInteger closeCalls =
        new java.util.concurrent.atomic.AtomicInteger();
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        return -1;
                      }

                      @Override
                      public void close() {
                        closeCalls.incrementAndGet();
                        throw new java.io.UncheckedIOException(
                            new IOException("discard close " + key));
                      }
                    })));
    BinaryResponse closingPdf =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary()).get().data();
    closingPdf.close();
    assertEquals(1, closeCalls.get());

    // 4. writeTo(Path) sanitizes streaming read failures after completion.
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        throw new java.io.UncheckedIOException(
                            new IOException("writeTo read " + key));
                      }
                    })));
    BinaryResponse failingWrite =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary()).get().data();
    java.nio.file.Path tmp = java.nio.file.Files.createTempFile("didit-stream", ".pdf");
    try {
      java.io.UncheckedIOException writeEx =
          assertThrows(java.io.UncheckedIOException.class, () -> failingWrite.writeTo(tmp));
      assertFalse(stackTraceOf(writeEx).contains(key), stackTraceOf(writeEx));
      assertFalse(stackTraceOf(writeEx).contains("writeTo read"), stackTraceOf(writeEx));
    } finally {
      java.nio.file.Files.deleteIfExists(tmp);
    }

    // 5. Direct stream() consumption sanitizes every InputStream operation after completion.
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() {
                        throw new java.io.UncheckedIOException(
                            new IOException("direct read " + key));
                      }

                      @Override
                      public long skip(long n) {
                        throw new IllegalStateException("direct skip " + key);
                      }

                      @Override
                      public int available() {
                        throw new IllegalStateException("direct available " + key);
                      }

                      @Override
                      public void reset() {
                        throw new IllegalStateException("direct reset " + key);
                      }

                      @Override
                      public void mark(int readlimit) {
                        throw new IllegalStateException("direct mark " + key);
                      }

                      @Override
                      public boolean markSupported() {
                        throw new IllegalStateException("direct markSupported " + key);
                      }

                      @Override
                      public void close() {
                        throw new java.io.UncheckedIOException(
                            new IOException("direct close " + key));
                      }
                    })));
    BinaryResponse directPdf =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary()).get().data();
    java.io.InputStream in = directPdf.stream();
    byte[] buf = new byte[4];
    for (org.junit.jupiter.api.function.Executable op :
        List.<org.junit.jupiter.api.function.Executable>of(
            in::read,
            () -> in.read(buf),
            () -> in.read(buf, 0, 4),
            in::readAllBytes,
            () -> in.readNBytes(4),
            () -> in.readNBytes(buf, 0, 4),
            () -> in.skip(1),
            in::available,
            in::reset,
            () -> in.transferTo(java.io.OutputStream.nullOutputStream()),
            in::close)) {
      IOException ioEx = assertThrows(IOException.class, op);
      assertFalse(stackTraceOf(ioEx).contains(key), stackTraceOf(ioEx));
    }
    java.io.UncheckedIOException markEx =
        assertThrows(java.io.UncheckedIOException.class, () -> in.mark(8));
    assertFalse(stackTraceOf(markEx).contains(key), stackTraceOf(markEx));
    java.io.UncheckedIOException markSuppEx =
        assertThrows(java.io.UncheckedIOException.class, in::markSupported);
    assertFalse(stackTraceOf(markSuppEx).contains(key), stackTraceOf(markSuppEx));
    // Standard argument validation still runs before delegating.
    assertThrows(IndexOutOfBoundsException.class, () -> in.read(buf, -1, 2));
    assertThrows(IllegalArgumentException.class, () -> in.readNBytes(-1));
    assertEquals(0, in.read(buf, 0, 0));

    // 6. Healthy authenticated streaming download still streams lazily and supports all InputStream
    // operations cleanly.
    byte[] payload = "%PDF-1.7-stream".getBytes(StandardCharsets.UTF_8);
    java.util.concurrent.atomic.AtomicInteger healthyReads =
        new java.util.concurrent.atomic.AtomicInteger();
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.of(Map.of("Content-Type", List.of("application/pdf"))),
                    new java.io.ByteArrayInputStream(payload) {
                      @Override
                      public synchronized int read(byte[] b, int off, int len) {
                        healthyReads.incrementAndGet();
                        return super.read(b, off, len);
                      }
                    })));
    BinaryResponse healthy =
        c.executeAsync(pdfReq, RequestOptions.none(), Responses.binary()).get().data();
    assertEquals(0, healthyReads.get(), "Healthy streaming download must remain lazy");
    try (java.io.InputStream hs = healthy.stream()) {
      assertTrue(hs.markSupported());
      assertEquals(payload.length, hs.available());
      hs.mark(16);
      assertEquals('%', hs.read());
      assertEquals(3, hs.skip(3));
      byte[] chunk = new byte[4];
      assertEquals(4, hs.read(chunk));
      assertEquals("-1.7", new String(chunk, StandardCharsets.UTF_8));
      byte[] tail = hs.readNBytes(7);
      assertEquals("-stream", new String(tail, StandardCharsets.UTF_8));
      hs.reset();
      byte[] head = new byte[4];
      assertEquals(4, hs.readNBytes(head, 0, 4));
      assertEquals("%PDF", new String(head, StandardCharsets.UTF_8));
      assertEquals("-1.7-stream", new String(hs.readAllBytes(), StandardCharsets.UTF_8));
    }
  }

  @Test
  void redactsCredentialsFromDiagnosticRequestPathsWithoutChangingRequestUri() {
    String key = "path/secret-key-" + "2".repeat(8);
    String keyPrefix = key.substring(0, key.length() - 3);
    String lowerEncodedKey = key.replace("/", "%2f");
    ApiClient c = new ApiClient(options().apiKey(key).maxRetries(0).debugLogging(false).build());

    // Same-origin next-page URI containing a lowercase percent-encoded full credential.
    URI echoedTarget =
        URI.create("https://verification.didit.me/v3/pets/" + lowerEncodedKey + "/next?offset=2");
    ApiRequest listReq = ApiRequest.builder("GET", "/v3/pets/").build();

    // Timeout with debug logging off must redact the diagnostic path while keeping the request URI.
    transport.fail(new HttpTimeoutException("timed out"));
    ApiTimeoutException timeoutEx =
        assertThrows(
            ApiTimeoutException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, echoedTarget)));
    assertEquals(
        echoedTarget,
        transport.requests().get(transport.requests().size() - 1).uri(),
        "Actual request URI must stay unchanged");
    assertFalse(timeoutEx.getMessage().contains(key), timeoutEx.getMessage());
    assertFalse(timeoutEx.getMessage().contains(lowerEncodedKey), timeoutEx.getMessage());
    assertFalse(timeoutEx.getMessage().contains(keyPrefix), timeoutEx.getMessage());
    assertTrue(timeoutEx.getMessage().contains("/v3/pets/[REDACTED]/next"), timeoutEx.getMessage());

    // Same-origin next-page URI containing only a genuinely truncated, lowercase percent-encoded
    // credential prefix (not the full key) must reach the transport unchanged while the timeout
    // message redacts it.
    String lowerEncodedPrefix = keyPrefix.replace("/", "%2f");
    URI truncatedTarget =
        URI.create(
            "https://verification.didit.me/v3/pets/" + lowerEncodedPrefix + "/next?offset=3");
    transport.fail(new HttpTimeoutException("timed out"));
    ApiTimeoutException truncatedTimeoutEx =
        assertThrows(
            ApiTimeoutException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, truncatedTarget)));
    assertEquals(
        truncatedTarget,
        transport.requests().get(transport.requests().size() - 1).uri(),
        "Actual truncated next-page URI must stay unchanged");
    assertFalse(
        truncatedTimeoutEx.getMessage().contains(keyPrefix), truncatedTimeoutEx.getMessage());
    assertFalse(
        truncatedTimeoutEx.getMessage().contains(lowerEncodedPrefix),
        truncatedTimeoutEx.getMessage());
    assertTrue(
        truncatedTimeoutEx.getMessage().contains("/v3/pets/[REDACTED]/next"),
        truncatedTimeoutEx.getMessage());

    // EOF-truncated encoded prefix at the end of the path (shorter than interior threshold).
    String shortPrefix = key.substring(0, 8);
    String lowerEncodedShortPrefix = shortPrefix.replace("/", "%2f");
    URI eofTruncatedTarget =
        URI.create(
            "https://verification.didit.me/v3/pets/" + lowerEncodedShortPrefix + "?offset=4");
    transport.fail(new HttpTimeoutException("timed out"));
    ApiTimeoutException eofTruncatedTimeoutEx =
        assertThrows(
            ApiTimeoutException.class,
            () ->
                ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, eofTruncatedTarget)));
    assertEquals(
        eofTruncatedTarget,
        transport.requests().get(transport.requests().size() - 1).uri(),
        "Actual EOF-truncated next-page URI must stay unchanged");
    assertFalse(
        eofTruncatedTimeoutEx.getMessage().contains(shortPrefix),
        eofTruncatedTimeoutEx.getMessage());
    assertFalse(
        eofTruncatedTimeoutEx.getMessage().contains(lowerEncodedShortPrefix),
        eofTruncatedTimeoutEx.getMessage());
    assertTrue(
        eofTruncatedTimeoutEx.getMessage().contains("/v3/pets/[REDACTED]"),
        eofTruncatedTimeoutEx.getMessage());

    // Transport-supplied ApiTimeoutException, ApiStatusException, DiditException, 2xx body read
    // failure, 2xx malformed JSON, 2xx handler failure, and 401 status error all use the redacted
    // diagnostic path.
    URI rawEchoTarget = URI.create("https://verification.didit.me/v3/pets/" + key + "/page2");
    transport.answer(r -> CompletableFuture.failedFuture(new ApiTimeoutException("raw", null)));
    ApiTimeoutException transportTimeout =
        assertThrows(
            ApiTimeoutException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(transportTimeout.getMessage().contains(key), transportTimeout.getMessage());
    assertTrue(
        transportTimeout.getMessage().contains("/v3/pets/[REDACTED]/page2"),
        transportTimeout.getMessage());

    transport.answer(
        r -> CompletableFuture.failedFuture(new RateLimitException("429", null, Headers.empty())));
    RateLimitException transportStatus =
        assertThrows(
            RateLimitException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(transportStatus.getMessage().contains(key), transportStatus.getMessage());
    assertTrue(
        transportStatus.getMessage().contains("/v3/pets/[REDACTED]/page2"),
        transportStatus.getMessage());

    transport.answer(r -> CompletableFuture.failedFuture(new DiditException("boom")));
    ApiConnectionException transportDidit =
        assertThrows(
            ApiConnectionException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(transportDidit.getMessage().contains(key), transportDidit.getMessage());
    assertTrue(
        transportDidit.getMessage().contains("/v3/pets/[REDACTED]/page2"),
        transportDidit.getMessage());

    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() throws IOException {
                        throw new IOException("reset");
                      }
                    })));
    ApiConnectionException readFailure =
        assertThrows(
            ApiConnectionException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(readFailure.getMessage().contains(key), readFailure.getMessage());
    assertTrue(
        readFailure.getMessage().contains("/v3/pets/[REDACTED]/page2"), readFailure.getMessage());

    transport.respond(200, "{not json");
    UnexpectedResponseException badJson =
        assertThrows(
            UnexpectedResponseException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(badJson.getMessage().contains(key), badJson.getMessage());
    assertTrue(badJson.getMessage().contains("/v3/pets/[REDACTED]/page2"), badJson.getMessage());

    transport.respond(200, "{}");
    UnexpectedResponseException decodeFail =
        assertThrows(
            UnexpectedResponseException.class,
            () ->
                ApiClient.await(
                    c.send(
                        listReq,
                        RequestOptions.none(),
                        resp -> {
                          throw new IllegalArgumentException("bad " + key);
                        },
                        rawEchoTarget)));
    assertFalse(decodeFail.getMessage().contains(key), decodeFail.getMessage());
    assertTrue(
        decodeFail.getMessage().contains("/v3/pets/[REDACTED]/page2"), decodeFail.getMessage());

    transport.respond(401, "{\"detail\":\"unauthorized\"}");
    ApiStatusException httpError =
        assertThrows(
            ApiStatusException.class,
            () -> ApiClient.await(c.send(listReq, RequestOptions.none(), JSON, rawEchoTarget)));
    assertFalse(httpError.getMessage().contains(key), httpError.getMessage());
    assertTrue(
        httpError.getMessage().contains("/v3/pets/[REDACTED]/page2"), httpError.getMessage());

    // Over-percent-encoded ASCII and multi-byte UTF-8 next-page paths are also redacted.
    String utfKey = "caf\u00e9/key-" + "3".repeat(8);
    String overEncoded = "%63af%c3%a9%2fkey-" + "3".repeat(8);
    ApiClient utfClient = new ApiClient(options().apiKey(utfKey).maxRetries(0).build());
    URI utfTarget = URI.create("https://verification.didit.me/v3/pets/" + overEncoded + "/next");
    transport.fail(new HttpTimeoutException("timed out"));
    ApiTimeoutException utfTimeout =
        assertThrows(
            ApiTimeoutException.class,
            () -> ApiClient.await(utfClient.send(listReq, RequestOptions.none(), JSON, utfTarget)));
    assertFalse(utfTimeout.getMessage().contains("caf"), utfTimeout.getMessage());
    assertFalse(utfTimeout.getMessage().contains("33333333"), utfTimeout.getMessage());
    assertTrue(
        utfTimeout.getMessage().contains("/v3/pets/[REDACTED]/next"), utfTimeout.getMessage());
  }

  @Test
  void decodingFailuresOn2xxResponsesStayDistinctFromConnectionFailures() {
    String key = "decode-err-key-" + "4".repeat(8);
    ApiClient authed = new ApiClient(options().apiKey(key).maxRetries(0).build());
    ApiRequest post = ApiRequest.builder("POST", "/v3/x/").build();

    // Authenticated caller: unchecked decoding failure in a custom ResponseHandler on a 200
    // response must be reported as sanitized UnexpectedResponseException, never
    // ApiConnectionException.
    transport.respond(200, "{\"ok\":true}");
    ResponseHandler<String> throwingHandler =
        response -> {
          throw new IllegalArgumentException("bad payload echoing " + key);
        };
    DiditException decodeEx =
        assertThrows(
            DiditException.class,
            () -> authed.execute(post, RequestOptions.none(), throwingHandler));
    assertInstanceOf(UnexpectedResponseException.class, decodeEx);
    assertFalse(decodeEx instanceof ApiConnectionException);
    assertNull(decodeEx.getCause());
    assertTrue(decodeEx.getMessage().contains("POST /v3/x/"), decodeEx.getMessage());
    assertTrue(decodeEx.getMessage().contains("IllegalArgumentException"), decodeEx.getMessage());
    assertFalse(stackTraceOf(decodeEx).contains(key), stackTraceOf(decodeEx));
    assertFalse(stackTraceOf(decodeEx).contains("bad payload"), stackTraceOf(decodeEx));

    // Plain DiditException thrown while decoding a 200 response also stays distinct from
    // ApiConnectionException.
    transport.respond(200, "{\"ok\":true}");
    UnexpectedResponseException diditDecodeEx =
        assertThrows(
            UnexpectedResponseException.class,
            () ->
                authed.execute(
                    post,
                    RequestOptions.none(),
                    response -> {
                      throw new DiditException("custom decode " + key);
                    }));
    assertNull(diditDecodeEx.getCause());
    assertFalse(stackTraceOf(diditDecodeEx).contains(key), stackTraceOf(diditDecodeEx));

    // Unauthenticated caller: preserves the original RuntimeException (also not a connection
    // error).
    ApiClient unauthed =
        new ApiClient(
            ClientOptions.builder()
                .environment(name -> null)
                .maxRetries(0)
                .transport(transport)
                .build());
    transport.respond(200, "{\"ok\":true}");
    IllegalArgumentException unauthedEx =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                unauthed.execute(
                    ApiRequest.builder("POST", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.none(),
                    response -> {
                      throw new IllegalArgumentException("unauthed decode error");
                    }));
    assertEquals("unauthed decode error", unauthedEx.getMessage());
  }

  @Test
  void protects2xxDebugLoggingAndDecodingErrorsWithoutChangingSuccessfulResponses() {
    String key = "MixedCase-Diag-Key-" + "6".repeat(8);
    String lowerKey = key.toLowerCase(java.util.Locale.ROOT);
    ApiClient c = new ApiClient(options().apiKey(key).debugLogging(true).maxRetries(0).build());

    // Capture real java.util.logging output from System.getLogger("me.didit").
    Logger jul = Logger.getLogger("me.didit");
    Level previousLevel = jul.getLevel();
    List<String> logged = new ArrayList<>();
    Handler capture =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            if (record != null && record.getMessage() != null) {
              Object[] params = record.getParameters();
              String msg =
                  params == null || params.length == 0
                      ? record.getMessage()
                      : java.text.MessageFormat.format(record.getMessage(), params);
              logged.add(msg);
            }
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    jul.setLevel(Level.INFO);
    jul.addHandler(capture);
    try {
      // 200 OK: logged request ID is sanitized, while caller receives the exact response.
      transport.respond(
          200,
          Map.of("Content-Type", "application/json", "X-Request-Id", "req-" + key),
          "{\"ok\":true}");
      RawResponse<JsonNode> ok = c.execute(get("/v3/x/"), RequestOptions.none(), JSON);
      assertEquals(200, ok.statusCode());
      assertEquals("req-" + key, ok.headers().requestId().orElseThrow());
      assertTrue(ok.data().get("ok").asBoolean());
      assertFalse(logged.isEmpty(), "Expected debug log record on 200 response");
      assertTrue(
          logged.stream().anyMatch(m -> m.contains("req-[REDACTED]")),
          "Expected sanitized request ID in log: " + logged);
      assertTrue(
          logged.stream().noneMatch(m -> m.contains(key)),
          "2xx debug log must never contain credential: " + logged);
    } finally {
      jul.removeHandler(capture);
      jul.setLevel(previousLevel);
    }

    // 200 with malformed JSON echoing key: parser cause and quoted token must not leak.
    transport.respond(200, Map.of("Content-Type", "application/json"), "{bad " + key);
    UnexpectedResponseException badJson =
        assertThrows(
            UnexpectedResponseException.class,
            () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertFalse(stackTraceOf(badJson).contains(key), stackTraceOf(badJson));
    assertNull(badJson.getCause());

    // 200 with non-JSON Content-Type echoing mixed-case key: neither raw nor lowercased key leaks.
    transport.respond(200, Map.of("Content-Type", "text/plain; echo=" + key), "ok");
    UnexpectedResponseException badType =
        assertThrows(
            UnexpectedResponseException.class,
            () -> c.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    String badTypeTrace = stackTraceOf(badType);
    assertFalse(badTypeTrace.contains(key), badTypeTrace);
    assertFalse(badTypeTrace.contains(lowerKey), badTypeTrace);
    assertTrue(badType.getMessage().contains("JSON"), badType.getMessage());

    // 200 returning a generated model whose field echoes the key: creation succeeds, and the lazy
    // generated getter reports field name and expected type without quoting the untrusted value.
    transport.respond(
        200,
        Map.of("Content-Type", "application/json"),
        "{\"session_id\":\"s-1\",\"session_number\":1,\"session_token\":\"tok\","
            + "\"url\":\"https://verify.didit.me/s/1\",\"status\":\"Not Started\","
            + "\"workflow_id\":\"wf-1\",\"workflow_version\":1,\"expires_at\":\""
            + key
            + "\"}");
    me.didit.types.SessionsCreateResponse created =
        c.execute(
                ApiRequest.builder("POST", "/v3/session/").build(),
                RequestOptions.none(),
                Responses.json(Conv.model(me.didit.types.SessionsCreateResponse::fromJson)))
            .data();
    UnexpectedResponseException badExpiresAt =
        assertThrows(UnexpectedResponseException.class, created::expiresAt);
    String expiresTrace = stackTraceOf(badExpiresAt);
    assertFalse(expiresTrace.contains(key), expiresTrace);
    assertTrue(badExpiresAt.getMessage().contains("expires_at"), badExpiresAt.getMessage());
    assertTrue(badExpiresAt.getMessage().contains("date-time"), badExpiresAt.getMessage());

    // Conv.DATE and Conv.map diagnostics also keep expected types without quoting untrusted text.
    UnexpectedResponseException badDate =
        assertThrows(
            UnexpectedResponseException.class,
            () -> Json.required(TestJson.parse("{\"dob\":\"" + key + "\"}"), "dob", Conv.DATE));
    assertFalse(stackTraceOf(badDate).contains(key), stackTraceOf(badDate));
    assertTrue(badDate.getMessage().contains("dob"), badDate.getMessage());
    assertTrue(badDate.getMessage().contains("date"), badDate.getMessage());

    UnexpectedResponseException badMap =
        assertThrows(
            UnexpectedResponseException.class,
            () ->
                Json.required(
                    TestJson.parse("{\"counts\":{\"" + key + "\":\"not-a-number\"}}"),
                    "counts",
                    Conv.map(Conv.LONG)));
    assertFalse(stackTraceOf(badMap).contains(key), stackTraceOf(badMap));
    assertTrue(badMap.getMessage().contains("counts"), badMap.getMessage());
    assertTrue(badMap.getMessage().contains("integer"), badMap.getMessage());
  }

  @Test
  void redactsOverlappingCredentialsAndPreservesCollidingErrorFieldsAndHeaders() {
    // Prefix overlap: apiKey is a prefix of accountToken.
    String shortKey = "overlap-cred-" + "7".repeat(8);
    String longTok = shortKey + "-suffix-999";
    ApiClient overlapClient =
        new ApiClient(options().apiKey(shortKey).accountToken(longTok).maxRetries(0).build());
    transport.respond(
        401,
        Map.of("Content-Type", "application/json"),
        "{\"detail\":\"invalid " + longTok + " and " + shortKey + "\"}");
    ApiStatusException overlapEx =
        assertThrows(
            ApiStatusException.class,
            () -> overlapClient.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    String detail = overlapEx.body().orElseThrow().get("detail").asText();
    assertEquals("invalid [REDACTED] and [REDACTED]", detail);
    assertFalse(overlapEx.getMessage().contains("suffix-999"));

    // Partial overlap: s1 = "abcdef000000", s2 = "000000xyzxyz", echoed = "abcdef000000xyzxyz".
    String left = "abcdef000000";
    String right = "000000xyzxyz";
    ApiClient partialClient =
        new ApiClient(options().apiKey(left).accountToken(right).maxRetries(0).build());
    transport.respond(
        401,
        Map.of("Content-Type", "application/json"),
        "{\"detail\":\"echo abcdef000000xyzxyz\"}");
    ApiStatusException partialEx =
        assertThrows(
            ApiStatusException.class,
            () -> partialClient.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertEquals("echo [REDACTED]", partialEx.body().orElseThrow().get("detail").asText());

    // Colliding JSON object keys and HTTP header names must preserve every diagnostic.
    String k1 = "first-secret-" + "8".repeat(8);
    String k2 = "second-secret-" + "9".repeat(8);
    ApiClient collideClient =
        new ApiClient(options().apiKey(k1).accountToken(k2).maxRetries(0).build());
    transport.respond(
        400,
        Map.of(
            "Content-Type", "application/json", "X-" + k1, "header-one", "x-" + k2, "header-two"),
        "{\"[REDACTED]\":\"safe-existing\",\""
            + k1
            + "\":\"diag-one\",\""
            + k2
            + "\":\"diag-two\"}");
    ApiStatusException collideEx =
        assertThrows(
            ApiStatusException.class,
            () -> collideClient.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    JsonNode body = collideEx.body().orElseThrow();
    assertEquals("safe-existing", body.get("[REDACTED]").asText());
    assertEquals("diag-one", body.get("[REDACTED]2").asText());
    assertEquals("diag-two", body.get("[REDACTED]3").asText());
    assertFalse(body.toString().contains(k1));
    assertFalse(body.toString().contains(k2));

    List<String> headerValues = collideEx.headers().allValues("X-[REDACTED]");
    assertEquals(
        2, headerValues.size(), "All colliding header values must be preserved: " + headerValues);
    assertTrue(headerValues.contains("header-one"));
    assertTrue(headerValues.contains("header-two"));
    assertFalse(collideEx.headers().map().toString().contains(k1));
    assertFalse(collideEx.headers().map().toString().contains(k2));
  }

  private static String stackTraceOf(Throwable t) {
    StringWriter sw = new StringWriter();
    t.printStackTrace(new PrintWriter(sw));
    return sw.toString();
  }

  @Test
  void retriesIdempotentRequestsOnServerErrors() {
    transport.respond(503, "{}").respond(502, "{}").respond(200, "{\"ok\":1}");
    RawResponse<JsonNode> r = client().execute(get("/v3/x/"), RequestOptions.none(), JSON);
    assertEquals(200, r.statusCode());
    assertEquals(3, transport.requests().size());
    assertEquals(2, delays.size());
    assertTrue(delays.get(0).toMillis() <= 500);
    assertTrue(delays.get(1).toMillis() <= 1000);
  }

  @Test
  void givesUpAfterMaxRetries() {
    for (int i = 0; i < 3; i++) {
      transport.respond(500, "{}");
    }
    assertThrows(
        InternalServerException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertEquals(3, transport.requests().size());
  }

  @Test
  void neverRetriesPostOrPatchAfterTheRequestMayHaveArrived() {
    transport.respond(503, "{}");
    assertThrows(
        InternalServerException.class,
        () ->
            client()
                .execute(
                    ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON));
    assertEquals(1, transport.requests().size());
    transport.respond(408, "{}");
    assertThrows(
        ApiStatusException.class,
        () ->
            client()
                .execute(
                    ApiRequest.builder("PATCH", "/v3/x/").build(), RequestOptions.none(), JSON));
    assertEquals(2, transport.requests().size());
    transport.fail(new IOException("connection reset"));
    ApiConnectionException e =
        assertThrows(
            ApiConnectionException.class,
            () ->
                client()
                    .execute(
                        ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON));
    assertTrue(e.getMessage().contains("IOException"));
    assertFalse(e.getMessage().contains("connection reset"));
    assertEquals(3, transport.requests().size());
    ApiClient unauthenticated =
        new ApiClient(
            ClientOptions.builder().environment(name -> null).transport(transport).build());
    transport.fail(new IOException("connection reset"));
    ApiConnectionException unauthConn =
        assertThrows(
            ApiConnectionException.class,
            () ->
                unauthenticated.execute(
                    ApiRequest.builder("POST", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.none(),
                    JSON));
    assertTrue(unauthConn.getMessage().contains("connection reset"));
    assertEquals(4, transport.requests().size());
    transport.fail(new HttpTimeoutException("read timed out"));
    assertThrows(
        ApiTimeoutException.class,
        () ->
            client()
                .execute(
                    ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON));
    assertEquals(5, transport.requests().size());
  }

  @Test
  void retriesPostOnRateLimitsAndConnectionsThatNeverOpened() {
    transport
        .respond(429, Map.of("Retry-After", "2"), "{}")
        .fail(new ConnectException("refused"))
        .respond(201, "{}");
    RawResponse<JsonNode> r =
        client().execute(ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON);
    assertEquals(201, r.statusCode());
    assertEquals(3, transport.requests().size());
    assertEquals(Duration.ofSeconds(2), delays.get(0));
    transport.fail(new HttpConnectTimeoutException("connect timed out")).respond(200, "{}");
    client().execute(ApiRequest.builder("PATCH", "/v3/x/").build(), RequestOptions.none(), JSON);
    assertEquals(5, transport.requests().size());
  }

  @Test
  void retriesGetOnConnectionErrorsAndTimeouts() {
    transport
        .fail(new IOException("reset"))
        .fail(new HttpTimeoutException("slow"))
        .respond(200, "{}");
    client().execute(get("/v3/x/"), RequestOptions.none(), JSON);
    assertEquals(3, transport.requests().size());
    for (int i = 0; i < 3; i++) {
      transport.fail(new HttpTimeoutException("slow"));
    }
    assertThrows(
        ApiTimeoutException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    transport.fail(new HttpConnectTimeoutException("connect"));
    ApiConnectionException e =
        assertThrows(
            ApiConnectionException.class,
            () ->
                client()
                    .execute(get("/v3/x/"), RequestOptions.builder().maxRetries(0).build(), JSON));
    assertFalse(e instanceof ApiTimeoutException);
  }

  @Test
  void aTransportBugIsNotRetried() {
    transport.answer(
        r -> {
          throw new IllegalStateException("bug");
        });
    ApiConnectionException e =
        assertThrows(
            ApiConnectionException.class,
            () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(e.getMessage().contains("IllegalStateException"));
    assertFalse(e.getMessage().contains("bug"));
    assertFalse(stackTraceOf(e).contains("bug"));
    assertEquals(1, transport.requests().size());

    ApiClient unauthenticated =
        new ApiClient(
            ClientOptions.builder().environment(name -> null).transport(transport).build());
    transport.answer(
        r -> {
          throw new IllegalStateException("bug");
        });
    ApiConnectionException unauth =
        assertThrows(
            ApiConnectionException.class,
            () ->
                unauthenticated.execute(
                    ApiRequest.builder("GET", "/v3/x/").auth(ApiRequest.Auth.NONE).build(),
                    RequestOptions.none(),
                    JSON));
    assertInstanceOf(IllegalStateException.class, unauth.getCause());
    assertEquals(2, transport.requests().size());
  }

  @Test
  void timesOutWhenNoResponseArrives() {
    transport.answer(r -> new CompletableFuture<>());
    ApiTimeoutException e =
        assertThrows(
            ApiTimeoutException.class,
            () ->
                client()
                    .execute(
                        ApiRequest.builder("POST", "/v3/x/").build(),
                        RequestOptions.builder().timeout(Duration.ofMillis(50)).build(),
                        JSON));
    assertTrue(e.getMessage().contains("50 ms"));
  }

  @Test
  void retryAfterParsing() {
    ZonedDateTime now = ZonedDateTime.parse("2026-11-01T10:00:00Z");
    assertEquals(
        Optional.of(Duration.ofMillis(1500)), ApiClient.RetryPolicy.parseRetryAfter("1.5", now));
    assertEquals(
        Optional.of(Duration.ofSeconds(30)),
        ApiClient.RetryPolicy.parseRetryAfter(
            now.plusSeconds(30).format(DateTimeFormatter.RFC_1123_DATE_TIME), now));
    assertEquals(
        Optional.of(Duration.ZERO),
        ApiClient.RetryPolicy.parseRetryAfter(
            now.minusSeconds(30).format(DateTimeFormatter.RFC_1123_DATE_TIME), now));
    assertEquals(Optional.empty(), ApiClient.RetryPolicy.parseRetryAfter("soon", now));
    assertEquals(Optional.empty(), ApiClient.RetryPolicy.parseRetryAfter("-1", now));
    assertEquals(Optional.empty(), ApiClient.RetryPolicy.parseRetryAfter("NaN", now));
    assertEquals(
        Duration.ofSeconds(60), ApiClient.RetryPolicy.delay(0, Optional.of("3600"), 0.5, now));
    assertEquals(
        Duration.ofMillis(250), ApiClient.RetryPolicy.delay(0, Optional.empty(), 0.5, now));
    assertEquals(
        Duration.ofMillis(500), ApiClient.RetryPolicy.delay(1, Optional.of("x"), 0.5, now));
    assertEquals(
        Duration.ofSeconds(8), ApiClient.RetryPolicy.delay(10, Optional.empty(), 1.0, now));
    assertTrue(ApiClient.RetryPolicy.retryableStatus(429, false));
    assertFalse(ApiClient.RetryPolicy.retryableStatus(500, false));
    assertTrue(ApiClient.RetryPolicy.retryableStatus(408, true));
    assertFalse(ApiClient.RetryPolicy.retryableStatus(404, true));
    assertTrue(
        ApiClient.RetryPolicy.failedBeforeSending(
            new IOException(new java.net.UnknownHostException("x"))));
    assertFalse(ApiClient.RetryPolicy.failedBeforeSending(new IOException("reset")));
  }

  @Test
  void unexpectedSuccessBodies() {
    transport.respond(200, Map.of("Content-Type", "text/html"), "<html></html>");
    assertThrows(
        UnexpectedResponseException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), Responses.json(Conv.STRING)));
    transport.respond(200, Map.of(), "");
    assertThrows(
        UnexpectedResponseException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), Responses.json(Conv.STRING)));
    transport.respond(200, Map.of(), "{bad json");
    assertThrows(
        UnexpectedResponseException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    transport.respond(200, "[1]");
    assertThrows(
        UnexpectedResponseException.class,
        () ->
            client()
                .execute(
                    get("/v3/x/"),
                    RequestOptions.none(),
                    Responses.json(Conv.model(Pet::fromJson))));
    transport.respond(204, Map.of(), "");
    assertNull(
        client()
            .execute(
                ApiRequest.builder("DELETE", "/v3/x/").build(),
                RequestOptions.none(),
                Responses.none())
            .data());
  }

  @Test
  void typedAndStatusDependentBodies() {
    transport.respond(200, "{\"name\":\"Rex\",\"age\":\"4\"}");
    Pet pet =
        client()
            .execute(
                get("/v3/pet/"), RequestOptions.none(), Responses.json(Conv.model(Pet::fromJson)))
            .data();
    assertEquals("Rex", pet.name());
    assertEquals(4L, pet.age().orElseThrow());
    transport.respond(202, "{\"job\":1}");
    Pet.Outcome outcome =
        client()
            .execute(
                get("/v3/pet/"),
                RequestOptions.none(),
                Responses.byStatus(Pet.Outcome::fromResponse))
            .data();
    assertEquals(202, outcome.statusCode());
    assertEquals(1, outcome._json().get("job").asInt());
    assertTrue(outcome.toString().contains("202"));
    assertTrue(outcome.equals(Pet.Outcome.fromResponse(202, TestJson.parse("{\"job\":1}"))));
    assertFalse(outcome.equals(Pet.Outcome.fromResponse(200, TestJson.parse("{\"job\":1}"))));
    assertEquals(
        outcome.hashCode(),
        Pet.Outcome.fromResponse(202, TestJson.parse("{\"job\":1}")).hashCode());
  }

  @Test
  void binaryResponsesStream() throws Exception {
    transport.respondBinary(200, "application/pdf", "%PDF-1.7".getBytes(StandardCharsets.UTF_8));
    BinaryResponse pdf =
        client()
            .execute(
                ApiRequest.builder("GET", "/v3/session/{id}/generate-pdf/")
                    .pathParam("id", "s")
                    .accept("application/pdf")
                    .build(),
                RequestOptions.none(),
                Responses.binary())
            .data();
    assertEquals("application/pdf, application/json", transport.only().header("Accept"));
    assertTrue(transport.only().raw().streamResponse());
    assertEquals("application/pdf", pdf.contentType().orElseThrow());
    assertEquals("%PDF-1.7", new String(pdf.bytes(), StandardCharsets.UTF_8));
    assertThrows(IllegalStateException.class, pdf::bytes);
    assertTrue(pdf.toString().contains("application/pdf"));

    BinaryResponse file =
        BinaryResponse.of(
            MockTransport.headers(
                Map.of("Content-Disposition", "attachment; filename=\"report.pdf\"")),
            new byte[] {1, 2});
    assertEquals("report.pdf", file.fileName().orElseThrow());
    java.nio.file.Path target = java.nio.file.Files.createTempFile("didit", ".pdf");
    try {
      assertEquals(2, file.writeTo(target));
      assertEquals(2, java.nio.file.Files.size(target));
    } finally {
      java.nio.file.Files.delete(target);
    }
    BinaryResponse stream = BinaryResponse.of(Headers.empty(), new byte[] {7});
    try (java.io.InputStream in = stream.stream()) {
      assertEquals(7, in.read());
    }
    stream.close();
    assertTrue(BinaryResponse.of(Headers.empty(), new byte[0]).fileName().isEmpty());
    assertTrue(
        BinaryResponse.of(
                MockTransport.headers(Map.of("Content-Disposition", "inline; filename=")),
                new byte[0])
            .fileName()
            .isEmpty());
    assertEquals(
        "a.csv",
        BinaryResponse.of(
                MockTransport.headers(Map.of("Content-Disposition", "attachment; FILENAME=a.csv")),
                new byte[0])
            .fileName()
            .orElseThrow());
  }

  @Test
  void asyncExecutionAndCancellation() throws Exception {
    transport.respond(200, "{\"a\":1}");
    CompletableFuture<RawResponse<JsonNode>> f =
        client().executeAsync(get("/v3/x/"), RequestOptions.none(), JSON);
    assertEquals(1, f.get().data().get("a").asInt());
    CompletableFuture<me.didit.core.TransportResponse> never = new CompletableFuture<>();
    transport.answer(r -> never);
    CompletableFuture<RawResponse<JsonNode>> pending =
        client().executeAsync(get("/v3/x/"), RequestOptions.none(), JSON);
    pending.cancel(true);
    assertTrue(never.isCancelled());
    CompletableFuture<RawResponse<JsonNode>> failed =
        new ApiClient(ClientOptions.builder().environment(n -> null).transport(transport).build())
            .executeAsync(get("/v3/x/"), RequestOptions.none(), JSON);
    ExecutionException e = assertThrows(ExecutionException.class, failed::get);
    assertInstanceOf(ConfigurationException.class, e.getCause());
  }

  @Test
  void awaitHandlesInterruptsAndCheckedFailures() {
    CompletableFuture<String> never = new CompletableFuture<>();
    Thread.currentThread().interrupt();
    assertThrows(ApiConnectionException.class, () -> ApiClient.await(never));
    assertTrue(Thread.interrupted());
    assertTrue(never.isCancelled());
    CompletableFuture<String> checked = CompletableFuture.failedFuture(new Exception("checked"));
    assertEquals(
        "Request failed",
        assertThrows(me.didit.errors.DiditException.class, () -> ApiClient.await(checked))
            .getMessage());
    CompletableFuture<String> error = CompletableFuture.failedFuture(new AssertionError("boom"));
    assertThrows(AssertionError.class, () -> ApiClient.await(error));
  }

  @Test
  void debugLoggingNeverFails() {
    transport.respond(503, "{}").respond(200, "{}").respond(404, "{}").fail(new IOException("x"));
    ApiClient client = new ApiClient(options().debugLogging(true).build());
    assertTrue(client.options().debugLogging());
    client.execute(get("/v3/x/"), RequestOptions.none(), JSON);
    assertThrows(
        NotFoundException.class, () -> client.execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertThrows(
        ApiConnectionException.class,
        () ->
            client.execute(
                ApiRequest.builder("POST", "/v3/x/").build(), RequestOptions.none(), JSON));
  }

  @Test
  void handlerFailuresSurfaceAsTheirOwnErrors() {
    transport.respond(200, "{}");
    ResponseHandler<String> broken =
        response -> {
          throw new UnexpectedResponseException("bad shape");
        };
    assertThrows(
        UnexpectedResponseException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), broken));
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    200,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() throws IOException {
                        throw new IOException("reset while reading");
                      }
                    })));
    assertThrows(
        ApiConnectionException.class,
        () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
  }

  @Test
  void errorBodyReadFailuresStillRaiseTheStatusError() {
    transport.answer(
        r ->
            CompletableFuture.completedFuture(
                new TransportResponse(
                    400,
                    Headers.empty(),
                    new java.io.InputStream() {
                      @Override
                      public int read() throws IOException {
                        throw new IOException("reset");
                      }
                    })));
    BadRequestException e =
        assertThrows(
            BadRequestException.class,
            () -> client().execute(get("/v3/x/"), RequestOptions.none(), JSON));
    assertTrue(e.body().isEmpty());
  }

  @Test
  void unusedConstructorsOfStatusExceptions() {
    Headers h = Headers.empty();
    assertEquals(403, new PermissionDeniedException("m", null, h).statusCode());
    assertEquals(409, new ConflictException("m", null, h).statusCode());
    assertEquals(429, new RateLimitException("m", null, h).statusCode());
    assertEquals(401, new AuthenticationException("m", null, h).statusCode());
    assertTrue(new ApiStatusException("m", 418, TestJson.parse("{\"a\":1}"), h).body().isPresent());
  }

  @Test
  void origins() {
    URI base = URI.create("https://verification.didit.me");
    assertEquals(
        "https://verification.didit.me/v3/sessions/?offset=10",
        ApiClient.Paths.sameOrigin(
                base, URI.create("http://verification.didit.me/v3/sessions/?offset=10"))
            .toString());
    assertEquals(
        "https://verification.didit.me/v3/x/?a=1",
        ApiClient.Paths.sameOrigin(base, URI.create("/v3/x/?a=1")).toString());
    assertThrows(
        UnexpectedResponseException.class,
        () -> ApiClient.Paths.sameOrigin(base, URI.create("https://evil.example.com/v3/")));
    assertThrows(
        UnexpectedResponseException.class,
        () ->
            ApiClient.Paths.sameOrigin(base, URI.create("https://verification.didit.me:8443/v3/")));
    assertEquals("", ApiClient.Paths.queryString(List.of()));
  }

  private static ApiRequest write(String method) {
    return ApiRequest.builder(method, "/v3/x/").build();
  }

  private static RequestOptions keyed() {
    return RequestOptions.builder().idempotencyKey("key-1").build();
  }

  @Test
  void sendsTheIdempotencyKeyOnWritesAndNotOnReads() {
    for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
      transport.respond(200, "{}");
      client().execute(write(method), keyed(), JSON);
      assertEquals(
          "key-1",
          transport.requests().get(transport.requests().size() - 1).header("Idempotency-Key"),
          method);
    }
    for (String method : List.of("GET", "HEAD")) {
      transport.respond(200, "{}");
      client().execute(write(method), keyed(), JSON);
      assertNull(
          transport.requests().get(transport.requests().size() - 1).header("Idempotency-Key"),
          method);
    }
  }

  @Test
  void theIdempotencyKeyIsNotAClientOption() {
    for (java.lang.reflect.Method method : ClientOptions.Builder.class.getMethods()) {
      assertFalse(method.getName().equals("idempotencyKey"), method.getName());
    }
    for (java.lang.reflect.Method method : me.didit.Didit.Builder.class.getMethods()) {
      assertFalse(method.getName().equals("idempotencyKey"), method.getName());
    }
  }

  @Test
  void rejectsInvalidIdempotencyKeysBeforeSending() {
    assertThrows(ConfigurationException.class, () -> RequestOptions.builder().idempotencyKey(""));
    assertThrows(
        ConfigurationException.class,
        () -> RequestOptions.builder().idempotencyKey("k".repeat(256)));
    assertThrows(ConfigurationException.class, () -> RequestOptions.builder().idempotencyKey(null));
    for (String bad :
        List.of("\u6ce8\u6587-1", "caf\u00e9", "a\nb", " order-1", "order-1 ", "   ")) {
      assertThrows(
          ConfigurationException.class, () -> RequestOptions.builder().idempotencyKey(bad));
    }
    assertEquals(
        "k".repeat(255),
        RequestOptions.builder().idempotencyKey("k".repeat(255)).build().idempotencyKey().get());
    assertTrue(transport.requests().isEmpty());
  }

  @Test
  void retriesPostAndPatchWithAKeyUsingTheSameKey() {
    for (String method : List.of("POST", "PATCH")) {
      int before = transport.requests().size();
      transport
          .respond(503, "{}")
          .fail(new HttpTimeoutException("slow"))
          .fail(new IOException("reset"))
          .respond(200, "{}");
      ApiClient client = new ApiClient(options().maxRetries(3).build());
      assertEquals(200, client.execute(write(method), keyed(), JSON).statusCode());
      List<RecordedRequest> sent =
          transport.requests().subList(before, transport.requests().size());
      assertEquals(4, sent.size(), method);
      for (RecordedRequest r : sent) {
        assertEquals("key-1", r.header("Idempotency-Key"));
      }
    }
  }

  @Test
  void aKeyedPostStopsAfterMaxRetries() {
    for (int i = 0; i < 3; i++) {
      transport.respond(500, "{}");
    }
    assertThrows(
        InternalServerException.class, () -> client().execute(write("POST"), keyed(), JSON));
    assertEquals(3, transport.requests().size());
  }

  @Test
  void retriesAKeyInProgressConflictHonouringRetryAfter() {
    transport
        .respond(
            409,
            Map.of("Retry-After", "1"),
            "{\"detail\":\"busy\",\"code\":\"idempotency_key_in_progress\"}")
        .respond(201, "{\"ok\":1}");
    RawResponse<JsonNode> r = client().execute(write("POST"), keyed(), JSON);
    assertEquals(201, r.statusCode());
    assertEquals(2, transport.requests().size());
    assertEquals(Duration.ofSeconds(1), delays.get(0));
    assertEquals("key-1", transport.requests().get(1).header("Idempotency-Key"));
  }

  @Test
  void aReusedKeyConflictIsRaisedAtOnce() {
    transport.respond(409, "{\"detail\":\"other body\",\"code\":\"idempotency_key_reused\"}");
    ConflictException e =
        assertThrows(ConflictException.class, () -> client().execute(write("POST"), keyed(), JSON));
    assertEquals(1, transport.requests().size());
    assertTrue(e.body().orElseThrow().get("code").asText().equals("idempotency_key_reused"));
    transport.respond(409, "{\"code\":\"idempotency_key_in_progress\"}");
    assertThrows(
        ConflictException.class,
        () -> client().execute(write("POST"), RequestOptions.none(), JSON));
    assertEquals(2, transport.requests().size());
  }

  @Test
  void theIdempotencyKeyOptionWinsOverAGeneratedParameter() {
    transport.respond(200, "{}");
    client()
        .execute(
            ApiRequest.builder("POST", "/v3/pets/")
                .params(Pet.builder().name("generated-key").build())
                .headerField("Idempotency-Key", "name")
                .body(ApiRequest.BodyEncoding.JSON)
                .build(),
            keyed(),
            JSON);
    RecordedRequest r = transport.only();
    assertEquals(List.of("key-1"), r.raw().headers().get("Idempotency-Key"));
  }

  @Test
  void aGeneratedKeyParameterAloneMakesPostRetryable() {
    transport.respond(503, "{}").respond(200, "{}");
    client()
        .execute(
            ApiRequest.builder("POST", "/v3/pets/")
                .params(Pet.builder().name("generated-key").build())
                .headerField("Idempotency-Key", "name")
                .body(ApiRequest.BodyEncoding.JSON)
                .build(),
            RequestOptions.none(),
            JSON);
    assertEquals(2, transport.requests().size());
    assertEquals("generated-key", transport.requests().get(1).header("Idempotency-Key"));
  }

  @Test
  void theIdempotencyKeyNeverAppearsInDebugLogs() {
    java.util.logging.Logger logger = java.util.logging.Logger.getLogger("me.didit");
    List<String> lines = new ArrayList<>();
    java.util.logging.Handler handler =
        new java.util.logging.Handler() {
          @Override
          public void publish(java.util.logging.LogRecord record) {
            lines.add(
                record.getMessage() + " " + java.util.Arrays.toString(record.getParameters()));
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    logger.addHandler(handler);
    try {
      transport.respond(503, "{}").respond(200, "{}");
      new ApiClient(options().debugLogging(true).build())
          .execute(
              write("POST"),
              RequestOptions.builder().idempotencyKey("secret-key-value").build(),
              JSON);
    } finally {
      logger.removeHandler(handler);
    }
    for (String line : lines) {
      assertFalse(line.contains("secret-key-value"), line);
    }
  }

  private static ApiRequest generatedKeyRequest(String value) {
    return ApiRequest.builder("POST", "/v3/pets/")
        .params(Pet.builder().name(value).build())
        .headerField("Idempotency-Key", "name")
        .body(ApiRequest.BodyEncoding.JSON)
        .build();
  }

  @Test
  void aNonAllowListedMethodNeverCarriesTheKey() {
    transport.respond(200, "{}").respond(200, "{}");
    client().execute(write("OPTIONS"), keyed(), JSON);
    assertNull(transport.requests().get(0).header("Idempotency-Key"));
    client()
        .execute(
            write("OPTIONS"),
            RequestOptions.builder().header("Idempotency-Key", "raw").build(),
            JSON);
    assertNull(transport.requests().get(1).header("Idempotency-Key"));
  }

  @Test
  void aClientDefaultIdempotencyKeyHeaderIsIgnored() {
    ApiClient client = new ApiClient(options().defaultHeader("idempotency-key", "default").build());
    transport.respond(503, "{}");
    assertThrows(
        InternalServerException.class,
        () -> client.execute(write("POST"), RequestOptions.none(), JSON));
    assertEquals(1, transport.requests().size());
    assertNull(transport.requests().get(0).header("Idempotency-Key"));
    transport.respond(503, "{}").respond(200, "{}");
    client.execute(write("POST"), keyed(), JSON);
    assertEquals(3, transport.requests().size());
    assertEquals("key-1", transport.requests().get(2).header("Idempotency-Key"));
  }

  @Test
  void aRawHeaderKeyIsOneHeaderAndMakesPostRetryable() {
    transport.respond(503, "{}").respond(200, "{}");
    client()
        .execute(
            write("POST"),
            RequestOptions.builder().header("idempotency-key", "raw-1").build(),
            JSON);
    assertEquals(2, transport.requests().size());
    for (RecordedRequest r : transport.requests()) {
      assertEquals(List.of("raw-1"), r.raw().headers().get("Idempotency-Key"));
      long count =
          r.raw().headers().keySet().stream()
              .filter(k -> k.equalsIgnoreCase("Idempotency-Key"))
              .count();
      assertEquals(1, count);
    }
  }

  @Test
  void rawHeaderAndGeneratedParameterKeysAreValidated() {
    for (String bad :
        List.of("", "k".repeat(256), "\u6ce8\u6587-1", "a\nb", " order-1", "order-1 ", "   ")) {
      assertThrows(
          ConfigurationException.class,
          () ->
              client()
                  .execute(
                      write("POST"),
                      RequestOptions.builder().header("Idempotency-Key", bad).build(),
                      JSON));
      assertThrows(
          ConfigurationException.class,
          () -> client().execute(generatedKeyRequest(bad), RequestOptions.none(), JSON));
    }
    assertTrue(transport.requests().isEmpty());
  }

  @Test
  void optionRawHeaderAndGeneratedParameterTogetherSendOneHeader() {
    transport.respond(200, "{}");
    client()
        .execute(
            generatedKeyRequest("from-param"),
            RequestOptions.builder()
                .header("idempotency-key", "from-raw")
                .idempotencyKey("from-option")
                .build(),
            JSON);
    RecordedRequest r = transport.only();
    assertEquals(List.of("from-option"), r.raw().headers().get("Idempotency-Key"));
    assertEquals(
        1,
        r.raw().headers().keySet().stream()
            .filter(k -> k.equalsIgnoreCase("Idempotency-Key"))
            .count());
  }

  @Test
  void aKeyedConflictWithANonJsonBodyIsRaisedAtOnce() {
    transport.respond(409, Map.of("Retry-After", "1"), "busy, try later");
    assertThrows(ConflictException.class, () -> client().execute(write("POST"), keyed(), JSON));
    assertEquals(1, transport.requests().size());
  }
}
