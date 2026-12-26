package me.didit.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import me.didit.errors.ApiStatusException;
import me.didit.errors.ConfigurationException;
import me.didit.testing.MockTransport;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * Property-based and exhaustive proofs for retry policy, exponential backoff monotonicity/caps,
 * Retry-After bounds, idempotency-key validation/scoping, and bounded attempt counts (DESIGN 6 &
 * 7).
 */
final class RetryAndIdempotencyInvariantsTest {
  private static final ZonedDateTime FIXED_NOW =
      ZonedDateTime.of(2026, 12, 8, 12, 0, 0, 0, ZoneOffset.UTC);

  @Provide
  Arbitrary<String> retryAfterHeaders() {
    return Arbitraries.oneOf(
        Arbitraries.doubles().between(-1000.0, 1e10).map(d -> Double.toString(d)),
        Arbitraries.of(
            "0",
            "-0.0",
            "-1",
            "0.5",
            "59.999",
            "60",
            "60.001",
            "1e20",
            "1e308",
            "Infinity",
            "-Infinity",
            "NaN",
            "",
            "not-a-date",
            DateTimeFormatter.RFC_1123_DATE_TIME.format(FIXED_NOW.minusSeconds(30)),
            DateTimeFormatter.RFC_1123_DATE_TIME.format(FIXED_NOW.plusSeconds(15)),
            DateTimeFormatter.RFC_1123_DATE_TIME.format(FIXED_NOW.plusSeconds(600))));
  }

  // -- 1. Exponential backoff monotonicity and cap bounds ---------------------

  @Property(tries = 300)
  void backoffCeilingIsMonotonicAndStrictlyBounded(
      @ForAll @IntRange(min = 0, max = 1000) int retry,
      @ForAll @DoubleRange(min = 0.0, max = 1.0, maxIncluded = false) double jitter) {
    Duration d = ApiClient.RetryPolicy.delay(retry, Optional.empty(), jitter, FIXED_NOW);
    assertFalse(d.isNegative(), "Delay must never be negative: " + d);
    assertTrue(
        d.compareTo(ApiClient.MAX_BACKOFF) <= 0, "Delay must never exceed MAX_BACKOFF (8s): " + d);

    // Exact ceiling at jitter = 1.0 is monotonically non-decreasing in retry and capped at 8s.
    Duration ceilingNow = ApiClient.RetryPolicy.delay(retry, Optional.empty(), 1.0, FIXED_NOW);
    Duration ceilingNext =
        ApiClient.RetryPolicy.delay(
            retry == Integer.MAX_VALUE ? retry : retry + 1, Optional.empty(), 1.0, FIXED_NOW);
    assertTrue(
        ceilingNext.compareTo(ceilingNow) >= 0,
        "Ceiling must be monotonically non-decreasing: retry=" + retry);
    assertTrue(ceilingNext.compareTo(ApiClient.MAX_BACKOFF) <= 0);
    assertTrue(d.compareTo(ceilingNow) <= 0, "Jittered delay must not exceed ceiling");
  }

  @Example
  void exactBackoffCeilingProgressionMatchesDesign7() {
    long[] expectedMs = {500, 1000, 2000, 4000, 8000, 8000, 8000};
    for (int retry = 0; retry < expectedMs.length; retry++) {
      Duration ceiling = ApiClient.RetryPolicy.delay(retry, Optional.empty(), 1.0, FIXED_NOW);
      assertEquals(expectedMs[retry], ceiling.toMillis(), "retry=" + retry);
    }
    // Extreme retry index never overflows.
    Duration extreme =
        ApiClient.RetryPolicy.delay(Integer.MAX_VALUE, Optional.empty(), 1.0, FIXED_NOW);
    assertEquals(ApiClient.MAX_BACKOFF, extreme);
  }

  @Property(tries = 300)
  void retryAfterDelayIsAlwaysBoundedByMaxRetryAfter(
      @ForAll @IntRange(min = 0, max = 10) int retry,
      @ForAll("retryAfterHeaders") String header,
      @ForAll @DoubleRange(min = 0.0, max = 1.0, maxIncluded = false) double jitter) {
    Duration delay = ApiClient.RetryPolicy.delay(retry, Optional.of(header), jitter, FIXED_NOW);
    assertFalse(delay.isNegative(), "Delay must never be negative for Retry-After=" + header);
    assertTrue(
        delay.compareTo(ApiClient.MAX_RETRY_AFTER) <= 0,
        "Delay must never exceed 60s for Retry-After=" + header + ", got " + delay);
  }

  @Property(tries = 100)
  void futureHttpDateRetryAfterIsBounded(
      @ForAll @LongRange(min = -3600, max = 3600) long offsetSeconds) {
    String httpDate =
        DateTimeFormatter.RFC_1123_DATE_TIME.format(FIXED_NOW.plusSeconds(offsetSeconds));
    Duration delay = ApiClient.RetryPolicy.delay(0, Optional.of(httpDate), 0.5, FIXED_NOW);
    if (offsetSeconds <= 0) {
      assertEquals(Duration.ZERO, delay);
    } else if (offsetSeconds <= 60) {
      assertEquals(Duration.ofSeconds(offsetSeconds), delay);
    } else {
      assertEquals(ApiClient.MAX_RETRY_AFTER, delay);
    }
  }

  // -- 2. Exhaustive HTTP status x method x idempotency-key retry proof -------

  @Example
  void exhaustiveRetryMatrixOverAll4xxAnd5xxStatuses() {
    for (int status = 400; status <= 599; status++) {
      boolean idempotentRetry = ApiClient.RetryPolicy.retryableStatus(status, true);
      boolean nonIdempotentRetry = ApiClient.RetryPolicy.retryableStatus(status, false);

      if (status == 429) {
        assertTrue(idempotentRetry, "429 must retry when idempotent");
        assertTrue(nonIdempotentRetry, "429 must retry even when non-idempotent");
      } else if (status == 408 || status >= 500) {
        assertTrue(idempotentRetry, status + " must retry when idempotent/keyed");
        assertFalse(nonIdempotentRetry, status + " must NEVER retry when non-idempotent/unkeyed");
      } else {
        assertFalse(idempotentRetry, status + " must NEVER retry via status policy");
        assertFalse(nonIdempotentRetry, status + " must NEVER retry via status policy");
      }
    }
  }

  @Example
  void endToEndMethodAnd409RetryContract() {
    List<String> idempotentMethods = List.of("GET", "HEAD", "PUT", "DELETE", "OPTIONS");
    List<String> nonIdempotentMethods = List.of("POST", "PATCH");

    // 500 on idempotent methods retries; 500 on unkeyed POST/PATCH never retries.
    for (String method : idempotentMethods) {
      assertEquals(2, countAttempts(method, 500, "{}", 1, null), method + " 500 should retry");
      assertEquals(1, countAttempts(method, 400, "{}", 2, null), method + " 400 must not retry");
      assertEquals(1, countAttempts(method, 404, "{}", 2, null), method + " 404 must not retry");
      assertEquals(1, countAttempts(method, 422, "{}", 2, null), method + " 422 must not retry");
    }
    for (String method : nonIdempotentMethods) {
      assertEquals(
          1,
          countAttempts(method, 500, "{}", 2, null),
          "Unkeyed " + method + " 500 must not retry");
      assertEquals(
          1,
          countAttempts(method, 408, "{}", 2, null),
          "Unkeyed " + method + " 408 must not retry");
      assertEquals(
          3, countAttempts(method, 429, "{}", 2, null), "Unkeyed " + method + " 429 must retry");
      assertEquals(
          3,
          countAttempts(method, 500, "{}", 2, "idem-key-1"),
          "Keyed " + method + " 500 must retry");
      assertEquals(
          3,
          countAttempts(method, 409, "{\"code\":\"idempotency_key_in_progress\"}", 2, "idem-key-1"),
          "Keyed " + method + " 409 in_progress must retry");
      assertEquals(
          1,
          countAttempts(method, 409, "{\"code\":\"idempotency_key_reused\"}", 2, "idem-key-1"),
          "Keyed " + method + " 409 reused must NOT retry");
      assertEquals(
          1,
          countAttempts(method, 409, "{\"code\":\"idempotency_key_in_progress\"}", 2, null),
          "Unkeyed " + method + " 409 must NOT retry");
    }
  }

  private static int countAttempts(
      String method, int status, String body, int maxRetries, String idempotencyKey) {
    AtomicInteger calls = new AtomicInteger();
    HttpTransport transport =
        req -> {
          calls.incrementAndGet();
          return CompletableFuture.completedFuture(
              new TransportResponse(
                  status,
                  MockTransport.headers(Map.of("Content-Type", "application/json")),
                  body.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        };
    ApiClient client =
        new ApiClient(
            ClientOptions.builder()
                .apiKey("test-key")
                .maxRetries(maxRetries)
                .environment(n -> null)
                .transport(transport)
                .scheduler(delay -> Runnable::run)
                .build());
    RequestOptions ro =
        idempotencyKey == null
            ? RequestOptions.none()
            : RequestOptions.builder().idempotencyKey(idempotencyKey).build();
    assertThrows(
        ApiStatusException.class,
        () ->
            client.execute(
                ApiRequest.builder(method, "/v3/test/").build(), ro, Responses.jsonNode()));
    return calls.get();
  }

  // -- 3. Bounded attempt count property --------------------------------------

  @Property(tries = 100)
  void attemptCountIsStrictlyBoundedByMaxRetriesPlusOne(
      @ForAll @IntRange(min = 0, max = 8) int maxRetries,
      @ForAll("httpErrorStatus") int status,
      @ForAll boolean withKey) {
    int attempts = countAttempts("POST", status, "{}", maxRetries, withKey ? "k-123" : null);
    assertTrue(attempts >= 1, "At least 1 attempt must occur");
    assertTrue(
        attempts <= maxRetries + 1,
        "Attempts (" + attempts + ") exceeded maxRetries+1 (" + (maxRetries + 1) + ")");

    boolean expectedRetryable = ApiClient.RetryPolicy.retryableStatus(status, withKey);
    assertEquals(expectedRetryable ? maxRetries + 1 : 1, attempts);
  }

  @Provide
  Arbitrary<Integer> httpErrorStatus() {
    return Arbitraries.integers().between(400, 599);
  }

  // -- 4. Idempotency-Key validation and method scoping invariants ------------

  @Property(tries = 300)
  void idempotencyKeyValidationMatchesExactAsciiSpec(@ForAll String candidate) {
    boolean expected =
        !candidate.isEmpty()
            && candidate.length() <= 255
            && candidate.charAt(0) != ' '
            && candidate.charAt(candidate.length() - 1) != ' '
            && candidate.chars().allMatch(c -> c >= 0x20 && c <= 0x7E);
    assertEquals(expected, RequestOptions.isValidIdempotencyKey(candidate));
    if (expected) {
      RequestOptions ro = RequestOptions.builder().idempotencyKey(candidate).build();
      assertEquals(Optional.of(candidate), ro.idempotencyKey());
    } else {
      assertThrows(
          ConfigurationException.class, () -> RequestOptions.builder().idempotencyKey(candidate));
    }
  }

  @Property(tries = 100)
  void idempotencyKeySentOnlyOnMutatingMethods(
      @ForAll("validKeys") String key, @ForAll("allMethods") String method) {
    MockTransport transport = new MockTransport();
    transport.respond(200, "{\"ok\":true}");
    ApiClient client =
        new ApiClient(
            ClientOptions.builder()
                .apiKey("test-key")
                .environment(n -> null)
                .transport(transport)
                .build());
    client.execute(
        ApiRequest.builder(method, "/v3/test/").build(),
        RequestOptions.builder().idempotencyKey(key).build(),
        Responses.jsonNode());

    boolean allowed =
        method.equals("POST")
            || method.equals("PUT")
            || method.equals("PATCH")
            || method.equals("DELETE");
    if (allowed) {
      assertEquals(key, transport.only().header("Idempotency-Key"));
    } else {
      assertNull(transport.only().header("Idempotency-Key"));
    }
  }

  @Provide
  Arbitrary<String> validKeys() {
    return Arbitraries.strings().withCharRange('!', '~').ofMinLength(1).ofMaxLength(255);
  }

  @Provide
  Arbitrary<String> allMethods() {
    return Arbitraries.of("GET", "HEAD", "OPTIONS", "POST", "PUT", "PATCH", "DELETE");
  }
}
