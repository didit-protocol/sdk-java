package me.didit.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import me.didit.errors.ApiConnectionException;
import me.didit.errors.ApiStatusException;
import me.didit.errors.AuthenticationException;
import me.didit.errors.BadRequestException;
import me.didit.errors.ConfigurationException;
import me.didit.errors.ConflictException;
import me.didit.errors.InternalServerException;
import me.didit.errors.NotFoundException;
import me.didit.errors.PermissionDeniedException;
import me.didit.errors.RateLimitException;
import me.didit.errors.UnprocessableEntityException;
import me.didit.testing.MockTransport;
import me.didit.types.SessionsCreateResponse;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/**
 * Property-based proofs for forward-compatible JSON deserialization, malformed/truncated error body
 * handling, secret redaction, and percent-encoding safety (DESIGN 5, 6, 7).
 */
final class ErrorAndDeserializationInvariantsTest {

  @Provide
  Arbitrary<String> unknownKeys() {
    // Use a synthetic extension prefix so generated keys never collide with schema-declared fields.
    return Arbitraries.strings()
        .all()
        .ofMinLength(0)
        .ofMaxLength(32)
        .map(suffix -> "x_unknown_" + suffix);
  }

  @Provide
  Arbitrary<JsonNode> arbitraryJsonValues() {
    return Arbitraries.oneOf(
        Arbitraries.strings().all().ofMaxLength(40).map(Json.nodes()::textNode),
        Arbitraries.longs().map(Json.nodes()::numberNode),
        Arbitraries.of(true, false).map(Json.nodes()::booleanNode),
        Arbitraries.just(Json.nodes().nullNode()),
        Arbitraries.strings()
            .ascii()
            .ofMaxLength(16)
            .map(
                s -> {
                  ObjectNode nested = Json.nodes().objectNode();
                  nested.put("nested", s);
                  return nested;
                }));
  }

  @Provide
  Arbitrary<byte[]> malformedOrArbitraryErrorBodies() {
    Arbitrary<byte[]> randomBytes =
        Arbitraries.bytes().array(byte[].class).ofMinSize(0).ofMaxSize(512);
    Arbitrary<byte[]> crafted =
        Arbitraries.of(
                "",
                "{",
                "{\"detail\":",
                "{\"detail\":\"unterminated",
                "{\"error\":{\"nested\":123}}",
                "<html><body>502 Bad Gateway</body></html>",
                "[1, 2, 3",
                "null",
                "\"plain string\"",
                "{\"detail\":\"" + "x".repeat(2000) + "\"}",
                "{\"a\":1}{\"b\":2}",
                "\u0000\u0001\u0002")
            .map(s -> s.getBytes(StandardCharsets.UTF_8));
    return Arbitraries.oneOf(randomBytes, crafted);
  }

  @Provide
  Arbitrary<String> secretApiKeys() {
    return Arbitraries.strings()
        .alpha()
        .numeric()
        .ofMinLength(16)
        .ofMaxLength(48)
        .map(s -> "didit_test_key_" + s);
  }

  // -- 1. Arbitrary unknown JSON fields never crash deserialization -----------

  @Property(tries = 250)
  void arbitraryUnknownJsonFieldsPreservedWithoutCrashing(
      @ForAll("unknownKeys") String k1,
      @ForAll("arbitraryJsonValues") JsonNode v1,
      @ForAll("unknownKeys") String k2,
      @ForAll("arbitraryJsonValues") JsonNode v2) {
    ObjectNode raw = Json.nodes().objectNode();
    raw.put("session_id", "11111111-1111-4111-8111-111111111111");
    raw.put("session_number", 7);
    raw.put("session_token", "tok");
    raw.put("vendor_data", "user-1");
    raw.put("status", "Not Started");
    raw.put("workflow_id", "22222222-2222-4222-8222-222222222222");
    raw.put("url", "https://verify.didit.me/s/1");
    raw.set(k1, v1);
    if (!k2.equals(k1)) {
      raw.set(k2, v2);
    }

    SessionsCreateResponse parsed = SessionsCreateResponse.fromJson(raw);
    assertEquals("11111111-1111-4111-8111-111111111111", parsed.sessionId());
    assertEquals(7L, parsed.sessionNumber());
    assertEquals("Not Started", parsed.status().value());

    Map<String, JsonNode> additional = parsed._additionalProperties();
    assertTrue(additional.containsKey(k1), "Unknown key must be preserved");
    assertEquals(v1, additional.get(k1));
    if (!k2.equals(k1)) {
      assertEquals(v2, additional.get(k2));
    }
    assertEquals(raw, parsed._json());
  }

  // -- 2. Malformed/truncated error bodies always produce typed exceptions ----

  @Property(tries = 300)
  void malformedErrorBodiesAlwaysProduceTypedExceptionWithoutLeakingApiKey(
      @ForAll @IntRange(min = 400, max = 599) int status,
      @ForAll("malformedOrArbitraryErrorBodies") byte[] errorBody,
      @ForAll("secretApiKeys") String apiKey) {
    String truncatedKey = apiKey.substring(0, apiKey.length() - 3);
    String prefixHalf = apiKey.substring(0, apiKey.length() / 2);
    ObjectNode echoedDetail = Json.nodes().objectNode();
    echoedDetail.put("detail", "upstream rejected credential " + apiKey);
    byte[] echoedMalformed =
        ("{\"detail\":\"truncated " + apiKey + " " + new String(errorBody, StandardCharsets.UTF_8))
            .getBytes(StandardCharsets.UTF_8);
    byte[] truncatedMidKey =
        ("{\"detail\":\"upstream rejected credential " + truncatedKey)
            .getBytes(StandardCharsets.UTF_8);
    byte[] plainTextEcho =
        ("<html>502 Bad Gateway: " + apiKey + "</html>").getBytes(StandardCharsets.UTF_8);
    byte[] plainTextTruncated =
        ("<html>502 Bad Gateway: " + truncatedKey + "</html>").getBytes(StandardCharsets.UTF_8);
    byte[] truncatedAtBoundary =
        ("<html>502 Bad Gateway: " + "x".repeat(290) + apiKey + "</html>")
            .getBytes(StandardCharsets.UTF_8);
    byte[] trailingTokens =
        ("{\"detail\":\"ok\"}{\"leak\":\"" + truncatedKey + "\"}").getBytes(StandardCharsets.UTF_8);

    List<byte[]> allCandidates =
        List.of(
            errorBody,
            Json.writeBytes(echoedDetail),
            echoedMalformed,
            truncatedMidKey,
            plainTextEcho,
            plainTextTruncated,
            truncatedAtBoundary,
            trailingTokens);

    for (byte[] candidate : allCandidates) {
      HttpTransport transport =
          req ->
              CompletableFuture.completedFuture(
                  new TransportResponse(
                      status,
                      MockTransport.headers(Map.of("Content-Type", "application/json")),
                      candidate));
      ApiClient client =
          new ApiClient(
              ClientOptions.builder()
                  .apiKey(apiKey)
                  .maxRetries(0)
                  .environment(n -> null)
                  .transport(transport)
                  .build());

      ApiStatusException ex =
          assertThrows(
              ApiStatusException.class,
              () ->
                  client.execute(
                      ApiRequest.builder("GET", "/v3/sessions/").build(),
                      RequestOptions.none(),
                      Responses.jsonNode()));

      assertEquals(status, ex.statusCode());
      assertStatusSubclass(status, ex);
      assertFalse(
          ex.getMessage().contains(apiKey), "Exception message must never leak API key: " + ex);
      assertFalse(
          ex.toString().contains(apiKey), "Exception toString must never leak API key: " + ex);
      assertFalse(
          ex.getMessage().contains(truncatedKey),
          "Exception message must never leak truncated API key: " + ex);
      assertFalse(
          ex.toString().contains(truncatedKey),
          "Exception toString must never leak truncated API key: " + ex);
      if (java.util.Arrays.equals(candidate, truncatedAtBoundary)) {
        assertFalse(
            ex.getMessage().contains(prefixHalf),
            "Message truncation must happen after redaction: " + ex);
      }
      if (java.util.Arrays.equals(candidate, truncatedMidKey)) {
        String bodyText = ex.body().orElseThrow().asText();
        assertTrue(bodyText.contains("upstream rejected credential"), bodyText);
        assertTrue(bodyText.contains("[REDACTED]"), bodyText);
      }
      if (java.util.Arrays.equals(candidate, plainTextTruncated)) {
        String bodyText = ex.body().orElseThrow().asText();
        assertTrue(bodyText.contains("502 Bad Gateway"), bodyText);
        assertTrue(bodyText.contains("[REDACTED]"), bodyText);
      }
      ex.body()
          .ifPresent(
              body -> {
                String rendered = body.toString();
                assertFalse(rendered.contains(apiKey), "Body must never leak API key: " + rendered);
                assertFalse(
                    rendered.contains(truncatedKey),
                    "Body must never leak truncated API key: " + rendered);
              });
    }
  }

  @Property(tries = 100)
  void connectionFailureAndToStringNeverLeakSecrets(@ForAll("secretApiKeys") String secret) {
    String truncatedSecret = secret.substring(0, secret.length() - 3);
    HttpTransport failing =
        req ->
            CompletableFuture.failedFuture(
                new IOException(
                    "connection reset while sending x-api-key="
                        + truncatedSecret
                        + " full="
                        + secret));
    ClientOptions options =
        ClientOptions.builder()
            .apiKey(secret)
            .accountToken(secret)
            .maxRetries(0)
            .environment(n -> null)
            .transport(failing)
            .build();

    assertFalse(options.toString().contains(secret), "ClientOptions.toString must redact secrets");

    Headers headers =
        Headers.of(
            Map.of(
                "x-api-key", List.of(secret),
                "Authorization", List.of("Bearer " + secret),
                "X-Signature-V2", List.of(secret),
                "Cookie", List.of("sid=" + secret)));
    assertFalse(headers.toString().contains(secret), "Headers.toString must redact secrets");

    Pet model = Pet.builder().name("Rex").apiToken(secret).build();
    assertFalse(model.toString().contains(secret), "JsonModel.toString must redact secrets");

    ApiClient client = new ApiClient(options);
    ApiConnectionException ex =
        assertThrows(
            ApiConnectionException.class,
            () ->
                client.execute(
                    ApiRequest.builder("GET", "/v3/sessions/").build(),
                    RequestOptions.none(),
                    Responses.jsonNode()));
    for (Throwable t = ex; t != null; t = t.getCause()) {
      String text = t.toString();
      assertFalse(text.contains(secret), "ApiConnectionException chain must never leak API key");
      assertFalse(
          text.contains(truncatedSecret),
          "ApiConnectionException chain must never leak truncated API key");
    }

    HttpTransport uncheckedFailing =
        req -> {
          throw new IllegalArgumentException(
              "invalid header value: \"" + truncatedSecret + " " + secret + "\"");
        };
    ApiClient uncheckedClient =
        new ApiClient(options.toBuilder().transport(uncheckedFailing).build());
    ApiConnectionException uncheckedEx =
        assertThrows(
            ApiConnectionException.class,
            () ->
                uncheckedClient.execute(
                    ApiRequest.builder("GET", "/v3/sessions/").build(),
                    RequestOptions.none(),
                    Responses.jsonNode()));
    for (Throwable t = uncheckedEx; t != null; t = t.getCause()) {
      String text = t.toString();
      assertFalse(text.contains(secret), "Unchecked transport failure must never leak API key");
      assertFalse(
          text.contains(truncatedSecret),
          "Unchecked transport failure must never leak truncated API key");
    }
  }

  private static void assertStatusSubclass(int status, ApiStatusException ex) {
    switch (status) {
      case 400:
        assertInstanceOf(BadRequestException.class, ex);
        break;
      case 401:
        assertInstanceOf(AuthenticationException.class, ex);
        break;
      case 403:
        assertInstanceOf(PermissionDeniedException.class, ex);
        break;
      case 404:
        assertInstanceOf(NotFoundException.class, ex);
        break;
      case 409:
        assertInstanceOf(ConflictException.class, ex);
        break;
      case 422:
        assertInstanceOf(UnprocessableEntityException.class, ex);
        break;
      case 429:
        assertInstanceOf(RateLimitException.class, ex);
        break;
      default:
        if (status >= 500) {
          assertInstanceOf(InternalServerException.class, ex);
        } else {
          assertEquals(ApiStatusException.class, ex.getClass());
        }
    }
  }

  @Property(tries = 200)
  void arbitraryOpenEnumStatusValuesNeverCrashDeserialization(@ForAll String futureStatus) {
    ObjectNode raw = Json.nodes().objectNode();
    raw.put("session_id", "11111111-1111-4111-8111-111111111111");
    raw.put("session_number", 1);
    raw.put("session_token", "tok");
    raw.put("status", futureStatus);
    raw.put("workflow_id", "22222222-2222-4222-8222-222222222222");
    raw.put("url", "https://verify.didit.me/s/1");

    SessionsCreateResponse parsed = SessionsCreateResponse.fromJson(raw);
    assertEquals(futureStatus, parsed.status().value());
  }

  // -- 3. Percent-encoding round-trip & path traversal guard ------------------

  @Property(tries = 300)
  void percentEncodingEmitsOnlyValidUriCharsAndRoundTrips(@ForAll("validUnicode") String raw) {
    String encoded = ApiClient.Paths.encode(raw);
    assertTrue(
        encoded.matches("([A-Za-z0-9._~-]|%[0-9A-F]{2})*"),
        "Invalid percent-encoded output: " + encoded);
    String decoded = URLDecoder.decode(encoded.replace("+", "%2B"), StandardCharsets.UTF_8);
    assertEquals(raw, decoded, "Percent-encoding must round-trip losslessly");
  }

  @Provide
  Arbitrary<String> validUnicode() {
    return Arbitraries.oneOf(
        Arbitraries.strings().ascii().ofMaxLength(64),
        Arbitraries.of(
            "",
            "a/b?c=d&e=f#g",
            "hello world+plus%20",
            "caf\u00e9/\u4e2d\u6587/\ud83d\ude00",
            "-._~unreserved0123456789"));
  }

  @Example
  void pathTraversalSegmentsRejectedBeforeSending() {
    for (String bad : List.of("", ".", "..")) {
      assertThrows(
          ConfigurationException.class, () -> ApiClient.Paths.segment("session_id", bad), bad);
    }
  }
}
