package me.didit.webhooks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import me.didit.Didit;
import me.didit.errors.ConfigurationException;
import me.didit.errors.WebhookVerificationException;
import me.didit.errors.WebhookVerificationException.Reason;
import me.didit.testing.SpecExamples;
import me.didit.testing.TestJson;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** Alert webhooks (DESIGN 9.5): the verifier and the typed alert union. */
final class AlertWebhooksTest {
  /**
   * The 12 examples published in openapi-25.json, signed with Python's {@code hmac} over {@code
   * X-Timestamp + "." + body}: an independent known answer for the Java signer.
   */
  private static final JsonNode EXAMPLES = load();

  private static final String SECRET = EXAMPLES.get("secret").textValue();
  private static final long TIMESTAMP = EXAMPLES.get("timestamp").longValue();
  // Synthetic test secret only (allowed by .gitleaks.toml).
  private static final String OTHER = "whsec_test_alert_other_fedcba9876543210";

  private static JsonNode load() {
    try (InputStream in =
        AlertWebhooksTest.class.getResourceAsStream("/alert-webhook-examples.json")) {
      return TestJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static VerifyOptions.Builder options(long now, String... secrets) {
    return VerifyOptions.alertBuilder()
        .secrets(List.of(secrets))
        .clock(Clock.fixed(Instant.ofEpochSecond(now), ZoneOffset.UTC));
  }

  private static VerifyOptions at(long now) {
    return options(now, SECRET).build();
  }

  private static JsonNode example(String type) {
    for (JsonNode e : EXAMPLES.get("examples")) {
      if (e.get("webhook_type").textValue().equals(type)) {
        return e;
      }
    }
    throw new AssertionError("no example for " + type);
  }

  private static byte[] bytes(String body) {
    return body.getBytes(StandardCharsets.UTF_8);
  }

  private static Map<String, String> headers(String timestamp, String signature) {
    Map<String, String> h = new LinkedHashMap<>();
    h.put("Content-Type", "application/json");
    h.put("X-Timestamp", timestamp);
    h.put("X-Signature-V2", signature);
    return h;
  }

  /** Signs like the alert sender: hex HMAC-SHA256 of {@code timestamp + "." + body}. */
  private static Map<String, String> sign(String body, long timestamp, String secret) {
    String t = Long.toString(timestamp);
    return headers(t, Webhooks.hmac(secret, bytes(t + "." + body)));
  }

  private static Reason reject(byte[] body, Map<String, ?> headers, VerifyOptions o) {
    return assertThrows(
            WebhookVerificationException.class,
            () -> Webhooks.verifyAlert(body, Webhooks.lookup(headers), o))
        .reason();
  }

  private static AlertEvent verifyExample(String type) {
    JsonNode e = example(type);
    return Webhooks.verifyAlert(
        bytes(e.get("body").textValue()),
        Webhooks.lookup(headers(Long.toString(TIMESTAMP), e.get("signature_v2").textValue())),
        at(TIMESTAMP));
  }

  @Test
  void signedFixturesMatchSyncedOpenApiExamples() {
    JsonNode webhooks = SpecExamples.document("verification.json").get("x-webhooks");
    Map<String, JsonNode> published = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> entry : webhooks.properties()) {
      if (entry.getKey().startsWith("alert.")) {
        JsonNode body = entry.getValue().at("/post/requestBody/content/application~1json/example");
        published.put(entry.getKey(), body);
      }
    }
    Map<String, JsonNode> signed = new LinkedHashMap<>();
    for (JsonNode fixture : EXAMPLES.get("examples")) {
      signed.put(
          fixture.get("webhook_type").textValue(), TestJson.parse(fixture.get("body").textValue()));
    }
    assertEquals(EXAMPLES.get("examples").size(), signed.size());
    assertEquals(published, signed);
  }

  @TestFactory
  Stream<DynamicTest> verifiesAndTypesEveryPublishedExample() {
    Map<String, Class<? extends AlertEvent>> classes = new LinkedHashMap<>();
    classes.put(VerificationInReviewAlertEvent.TYPE, VerificationInReviewAlertEvent.class);
    classes.put(
        BusinessVerificationInReviewAlertEvent.TYPE, BusinessVerificationInReviewAlertEvent.class);
    classes.put(TransactionHeldAlertEvent.TYPE, TransactionHeldAlertEvent.class);
    classes.put(AmlMonitoringHitAlertEvent.TYPE, AmlMonitoringHitAlertEvent.class);
    classes.put(BillingLowBalanceAlertEvent.TYPE, BillingLowBalanceAlertEvent.class);
    classes.put(
        BillingBankConnectionsEndingAlertEvent.TYPE, BillingBankConnectionsEndingAlertEvent.class);
    classes.put(BillingAutorefillFailedAlertEvent.TYPE, BillingAutorefillFailedAlertEvent.class);
    classes.put(BillingBackupCardChargedAlertEvent.TYPE, BillingBackupCardChargedAlertEvent.class);
    classes.put(WebhookDeliveryFailingAlertEvent.TYPE, WebhookDeliveryFailingAlertEvent.class);
    classes.put(ServiceDegradedAlertEvent.TYPE, ServiceDegradedAlertEvent.class);
    classes.put(ServiceRecoveredAlertEvent.TYPE, ServiceRecoveredAlertEvent.class);
    classes.put(TestAlertEvent.TYPE, TestAlertEvent.class);
    assertEquals(12, EXAMPLES.get("examples").size());
    return StreamSupport.stream(EXAMPLES.get("examples").spliterator(), false)
        .map(
            e ->
                DynamicTest.dynamicTest(
                    e.get("webhook_type").textValue(),
                    () -> {
                      String type = e.get("webhook_type").textValue();
                      AlertEvent alert = verifyExample(type);
                      JsonNode payload = TestJson.parse(e.get("body").textValue());
                      assertInstanceOf(classes.get(type), alert);
                      assertTrue(alert.isVerified());
                      assertEquals(type, alert.webhookType());
                      assertEquals(
                          Optional.of(payload.get("alert_id").textValue()), alert.alertId());
                      assertEquals(
                          Optional.of(payload.get("created_at").longValue()), alert.createdAt());
                      assertEquals(
                          Optional.of(payload.get("severity").textValue()), alert.severity());
                      assertEquals(
                          Optional.of(payload.at("/organization/id").textValue()),
                          alert.organizationId());
                      assertEquals(Optional.of(""), alert.organizationName());
                      assertEquals(Optional.of(payload.get("title").textValue()), alert.title());
                      assertEquals(
                          Optional.of(payload.get("subtitle").textValue()), alert.subtitle());
                      assertEquals(Optional.of(payload.get("url").textValue()), alert.url());
                      assertEquals(
                          Optional.of(payload.at("/data/event").textValue()), alert.event());
                      assertEquals(
                          Optional.of(payload.at("/data/label").textValue()), alert.label());
                      assertEquals(
                          Optional.of(payload.at("/data/value").textValue()), alert.value());
                      TestJson.assertJsonEquals(payload.get("data"), alert.data());
                      TestJson.assertJsonEquals(payload, alert._json());
                    }));
  }

  @Test
  void readsTheAlertSpecificDataKeys() {
    BillingAutorefillFailedAlertEvent refill =
        (BillingAutorefillFailedAlertEvent) verifyExample(BillingAutorefillFailedAlertEvent.TYPE);
    assertEquals(Optional.of(true), refill.paused());

    ServiceDegradedAlertEvent down =
        (ServiceDegradedAlertEvent) verifyExample(ServiceDegradedAlertEvent.TYPE);
    assertEquals(Optional.of("service_aml_screening"), down.service());
    assertEquals(Optional.of("degraded"), down.status());
    assertEquals(Optional.of("degraded"), down.state());
    assertEquals(Optional.of("00000000-0000-4000-8000-000000000005"), down.incidentId());
    assertEquals(Optional.of("AML screening"), down.serviceName());
    assertEquals(Optional.of(""), down.affected());
    assertEquals(Optional.of(""), down.countryName());
    assertEquals(Optional.of(OffsetDateTime.parse("2026-11-25T08:00:00Z")), down.startedAt());
    assertEquals(Optional.empty(), down.resolvedAt());
    assertEquals(Optional.empty(), down.durationMinutes());
    assertEquals(Optional.of("AML screening is degraded."), down.incidentTitle());
    assertTrue(down.incidentBody().isPresent());
    assertEquals(Optional.of("Service degraded"), down.title());

    ServiceRecoveredAlertEvent up =
        (ServiceRecoveredAlertEvent) verifyExample(ServiceRecoveredAlertEvent.TYPE);
    assertEquals(Optional.of("recovered"), up.status());
    assertEquals(Optional.of(OffsetDateTime.parse("2026-11-25T08:00:00Z")), up.startedAt());
    assertEquals(Optional.of(OffsetDateTime.parse("2026-11-25T08:15:00Z")), up.resolvedAt());
    assertEquals(Optional.of(15L), up.durationMinutes());
  }

  @Test
  void javaSignerMatchesThePythonKnownAnswer() {
    for (JsonNode e : EXAMPLES.get("examples")) {
      String body = e.get("body").textValue();
      assertEquals(
          e.get("signature_v2").textValue(), sign(body, TIMESTAMP, SECRET).get("X-Signature-V2"));
    }
  }

  @Test
  void matchesTheSharedKnownAnswerVector() {
    // The vector in DESIGN 9.5, the same in all seven SDKs.
    String secret = "whsec_test_alert_0123456789abcdef";
    String body = "{\"alert_id\":\"alt_000000000000000c\",\"webhook_type\":\"alert.test\"}";
    String signature = "eabd9c5f20bfde457bbdc509e0785a42e3719c6940d78b2d77fb9e248344a338";
    AlertEvent alert =
        Webhooks.verifyAlert(
            bytes(body), headers("1795594511", signature), options(1795594511L, secret).build());
    assertInstanceOf(TestAlertEvent.class, alert);
    assertEquals(Optional.of("alt_000000000000000c"), alert.alertId());
  }

  @Test
  void acceptsRawBytesThroughTheStaticAndClientHelpers() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    long now = Instant.now().getEpochSecond();
    Map<String, String> h = sign(body, now, SECRET);
    assertInstanceOf(TestAlertEvent.class, Webhooks.verifyAlert(bytes(body), h, SECRET));
    Didit client = Didit.builder().environment(name -> null).build();
    assertInstanceOf(TestAlertEvent.class, client.webhooks().verifyAlert(bytes(body), h, at(now)));
    assertInstanceOf(TestAlertEvent.class, client.webhooks().verifyAlert(bytes(body), h, SECRET));
    assertInstanceOf(
        TestAlertEvent.class,
        client.webhooks().verifyAlert(bytes(body), h::get, VerifyOptions.of(SECRET)));
  }

  @Test
  void headerNamesAreCaseInsensitive() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> signed = sign(body, TIMESTAMP, SECRET);
    Map<String, Object> lower = new LinkedHashMap<>();
    lower.put("x-timestamp", List.of(signed.get("X-Timestamp")));
    lower.put("x-signature-v2", signed.get("X-Signature-V2"));
    assertInstanceOf(TestAlertEvent.class, Webhooks.verifyAlert(bytes(body), lower, at(TIMESTAMP)));
  }

  @Test
  void rejectsDuplicateSigningHeaders() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> signed = sign(body, TIMESTAMP, SECRET);
    Map<String, Object> headers = new LinkedHashMap<>(signed);
    String signature = signed.get("X-Signature-V2");
    headers.put("X-Signature-V2", List.of(signature, signature));
    assertEquals(
        Reason.INVALID_SIGNATURE,
        assertThrows(
                WebhookVerificationException.class,
                () -> Webhooks.verifyAlert(bytes(body), headers, at(TIMESTAMP)))
            .reason());
    headers.put("x-timestamp", signed.get("X-Timestamp"));
    assertEquals(
        Reason.MISSING_TIMESTAMP,
        assertThrows(
                WebhookVerificationException.class,
                () -> Webhooks.verifyAlert(bytes(body), headers, at(TIMESTAMP)))
            .reason());
  }

  @Test
  void mapReceiverRejectsUntrimmedSignatureInList() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> signed = sign(body, TIMESTAMP, SECRET);
    Map<String, Object> headers = new LinkedHashMap<>(signed);
    headers.put("X-Signature-V2", List.of(" " + signed.get("X-Signature-V2")));
    assertEquals(
        Reason.INVALID_SIGNATURE,
        assertThrows(
                WebhookVerificationException.class,
                () -> Webhooks.verifyAlert(bytes(body), headers, at(TIMESTAMP)))
            .reason());
  }

  @Test
  void rejectsChangedBytes() {
    String body = example(BillingLowBalanceAlertEvent.TYPE).get("body").textValue();
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    String changed = body.replace("$12.00", "$99.00");
    assertEquals(Reason.INVALID_SIGNATURE, reject(bytes(changed), h, at(TIMESTAMP)));
    // The same JSON with other bytes (pretty-printed, as a framework might re-serialise it).
    String reserialised = TestJson.parse(body).toPrettyString();
    assertEquals(Reason.INVALID_SIGNATURE, reject(bytes(reserialised), h, at(TIMESTAMP)));
    assertEquals(Reason.INVALID_SIGNATURE, reject(bytes(body + "\n"), h, at(TIMESTAMP)));
  }

  @Test
  void rejectsAChangedTimestampHeader() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    h.put("X-Timestamp", Long.toString(TIMESTAMP + 1));
    assertEquals(Reason.INVALID_SIGNATURE, reject(bytes(body), h, at(TIMESTAMP)));
  }

  @Test
  void rejectsInvalidSignatures() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    byte[] raw = bytes(body);
    String t = Long.toString(TIMESTAMP);
    assertEquals(
        Reason.INVALID_SIGNATURE, reject(raw, sign(body, TIMESTAMP, OTHER), at(TIMESTAMP)));
    // The secret without its whsec_ prefix is a different key.
    assertEquals(
        Reason.INVALID_SIGNATURE,
        reject(raw, sign(body, TIMESTAMP, SECRET.substring(6)), at(TIMESTAMP)));
    String good = sign(body, TIMESTAMP, SECRET).get("X-Signature-V2");
    assertEquals(
        Reason.INVALID_SIGNATURE,
        reject(raw, headers(t, good.toUpperCase(java.util.Locale.ROOT)), at(TIMESTAMP)));
    assertEquals(Reason.INVALID_SIGNATURE, reject(raw, headers(t, good + "00"), at(TIMESTAMP)));
    assertEquals(Reason.INVALID_SIGNATURE, reject(raw, headers(t, "not-hex"), at(TIMESTAMP)));
    // The signature is checked as received: surrounding whitespace is not trimmed away.
    assertEquals(Reason.INVALID_SIGNATURE, reject(raw, headers(t, good + " "), at(TIMESTAMP)));
    assertEquals(Reason.INVALID_SIGNATURE, reject(raw, headers(t, " " + good), at(TIMESTAMP)));
    assertEquals(Reason.INVALID_SIGNATURE, reject(raw, headers(t, good + "\t"), at(TIMESTAMP)));
    // The verification-webhook signature (HMAC of the body alone) does not count for alerts.
    assertEquals(
        Reason.INVALID_SIGNATURE,
        reject(raw, headers(t, Webhooks.hmac(SECRET, raw)), at(TIMESTAMP)));
    // A second secret in the options is tried too.
    assertInstanceOf(
        TestAlertEvent.class,
        Webhooks.verifyAlert(
            raw, sign(body, TIMESTAMP, OTHER), options(TIMESTAMP, SECRET, OTHER).build()));
  }

  @Test
  void rejectsMissingHeaders() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    byte[] raw = bytes(body);
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    Map<String, String> noSignature = new LinkedHashMap<>(h);
    noSignature.remove("X-Signature-V2");
    assertEquals(Reason.MISSING_SIGNATURE, reject(raw, noSignature, at(TIMESTAMP)));
    Map<String, String> emptySignature = new LinkedHashMap<>(h);
    emptySignature.put("X-Signature-V2", "");
    assertEquals(Reason.MISSING_SIGNATURE, reject(raw, emptySignature, at(TIMESTAMP)));
    Map<String, String> verificationOnly = new LinkedHashMap<>(noSignature);
    verificationOnly.put("X-Signature", Webhooks.hmac(SECRET, raw));
    assertEquals(Reason.MISSING_SIGNATURE, reject(raw, verificationOnly, at(TIMESTAMP)));
    Map<String, String> noTimestamp = new LinkedHashMap<>(h);
    noTimestamp.remove("X-Timestamp");
    assertEquals(Reason.MISSING_TIMESTAMP, reject(raw, noTimestamp, at(TIMESTAMP)));
    String t = Long.toString(TIMESTAMP);
    List<String> malformed =
        List.of(
            "",
            "  ",
            "17955.5",
            "-1",
            "+" + t,
            "1e9",
            "abc",
            " " + t,
            t + " ",
            t + "\n",
            "\u0661\u0662"); // non-ASCII digits
    for (String bad : malformed) {
      Map<String, String> badTimestamp = new LinkedHashMap<>(h);
      badTimestamp.put("X-Timestamp", bad);
      assertEquals(Reason.MISSING_TIMESTAMP, reject(raw, badTimestamp, at(TIMESTAMP)), bad);
    }
  }

  @Test
  void enforcesTheFiveMinuteTolerance() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    byte[] raw = bytes(body);
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    assertInstanceOf(TestAlertEvent.class, Webhooks.verifyAlert(raw, h, at(TIMESTAMP + 300)));
    assertInstanceOf(TestAlertEvent.class, Webhooks.verifyAlert(raw, h, at(TIMESTAMP - 300)));
    assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, reject(raw, h, at(TIMESTAMP + 301)));
    assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, reject(raw, h, at(TIMESTAMP - 301)));
    Instant signedAt = Instant.ofEpochSecond(TIMESTAMP);
    VerifyOptions justExpired =
        options(TIMESTAMP, SECRET)
            .clock(Clock.fixed(signedAt.plusSeconds(300).plusNanos(1), ZoneOffset.UTC))
            .build();
    assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, reject(raw, h, justExpired));
    VerifyOptions justBefore =
        options(TIMESTAMP, SECRET)
            .clock(Clock.fixed(signedAt.minusMillis(250), ZoneOffset.UTC))
            .tolerance(Duration.ofMillis(250))
            .build();
    String padded = "0".repeat(24) + TIMESTAMP;
    Map<String, String> paddedHeaders =
        headers(padded, Webhooks.hmac(SECRET, bytes(padded + "." + body)));
    assertInstanceOf(TestAlertEvent.class, Webhooks.verifyAlert(raw, paddedHeaders, justBefore));
    // An oversized run of digits is a number far from now, not a malformed header.
    Map<String, String> huge = new LinkedHashMap<>(h);
    huge.put("X-Timestamp", "1".repeat(21));
    assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, reject(raw, huge, at(TIMESTAMP)));
    // Exercise the default system clock without depending on the recorded delivery date.
    Map<String, String> expired = sign(body, Instant.now().getEpochSecond() - 301, SECRET);
    assertEquals(
        Reason.TIMESTAMP_OUT_OF_TOLERANCE,
        assertThrows(
                WebhookVerificationException.class,
                () -> Webhooks.verifyAlert(raw, expired, SECRET))
            .reason());
  }

  @Test
  void checksFreshnessAndSignatureBeforeParsing() {
    byte[] garbage = bytes("not json {");
    Map<String, String> stale = sign("not json {", TIMESTAMP, SECRET);
    assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, reject(garbage, stale, at(TIMESTAMP + 3600)));
    Map<String, String> wrong = sign("not json {", TIMESTAMP, OTHER);
    assertEquals(Reason.INVALID_SIGNATURE, reject(garbage, wrong, at(TIMESTAMP)));
    // Correctly signed but not a JSON object: rejected only after the signature passed.
    assertEquals(Reason.INVALID_PAYLOAD, reject(garbage, stale, at(TIMESTAMP)));
    assertEquals(
        Reason.INVALID_PAYLOAD,
        reject(bytes("[1]"), sign("[1]", TIMESTAMP, SECRET), at(TIMESTAMP)));
    byte[] notUtf8 = {'{', (byte) 0xff, '}'};
    String tt = Long.toString(TIMESTAMP);
    Map<String, String> signedNotUtf8 =
        headers(tt, Webhooks.hmac(SECRET, bytes(tt + "."), notUtf8));
    assertEquals(Reason.INVALID_PAYLOAD, reject(notUtf8, signedNotUtf8, at(TIMESTAMP)));
    // An unsigned body that is not JSON fails on the signature, never on parsing.
    Map<String, String> unsigned = headers(tt, "0".repeat(64));
    assertEquals(Reason.INVALID_SIGNATURE, reject(garbage, unsigned, at(TIMESTAMP)));
  }

  @Test
  void rejectsASignedAlertWithoutAStringWebhookType() {
    for (String body : List.of("{}", "{\"webhook_type\":123}", "{\"event_type\":\"alert.test\"}")) {
      assertEquals(
          Reason.INVALID_PAYLOAD,
          reject(bytes(body), sign(body, TIMESTAMP, SECRET), at(TIMESTAMP)));
    }
  }

  @Test
  void checksHeadersBeforeReadingTheBody() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    long now = Instant.now().getEpochSecond();
    Map<String, String> h = sign(body, now, SECRET);
    java.util.concurrent.atomic.AtomicInteger reads =
        new java.util.concurrent.atomic.AtomicInteger();
    java.util.function.Supplier<byte[]> counting =
        () -> {
          reads.incrementAndGet();
          return bytes(body);
        };
    Map<String, String> padded = new LinkedHashMap<>(h);
    padded.put("X-Timestamp", " " + h.get("X-Timestamp"));
    Map<String, String> upper = new LinkedHashMap<>(h);
    upper.put("X-Signature-V2", h.get("X-Signature-V2").toUpperCase(java.util.Locale.ROOT));
    Map<String, String> missing = new LinkedHashMap<>(h);
    missing.remove("X-Signature-V2");
    Map<String, String> stale = sign(body, now - 3600, SECRET);
    Map<String, Reason> cases = new LinkedHashMap<>();
    cases.put("padded", Reason.MISSING_TIMESTAMP);
    cases.put("upper", Reason.INVALID_SIGNATURE);
    cases.put("missing", Reason.MISSING_SIGNATURE);
    cases.put("stale", Reason.TIMESTAMP_OUT_OF_TOLERANCE);
    Map<String, Map<String, String>> inputs =
        Map.of("padded", padded, "upper", upper, "missing", missing, "stale", stale);
    for (Map.Entry<String, Reason> c : cases.entrySet()) {
      Map<String, String> in = inputs.get(c.getKey());
      assertEquals(
          c.getValue(),
          assertThrows(
                  WebhookVerificationException.class,
                  () ->
                      Webhooks.authenticateAlert(
                          counting, Webhooks.lookup(in), VerifyOptions.of(SECRET)))
              .reason(),
          c.getKey());
      assertEquals(0, reads.get(), c.getKey());
    }
    Webhooks.authenticateAlert(counting, Webhooks.lookup(h), VerifyOptions.of(SECRET));
    assertEquals(1, reads.get());
  }

  @Test
  void rejectsASignedAlertThatIsNotUtf8EvenWhenItLooksLikeUtf16() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    byte[] utf16 = body.getBytes(java.nio.charset.StandardCharsets.UTF_16BE);
    String t = Long.toString(TIMESTAMP);
    Map<String, String> h = headers(t, Webhooks.hmac(SECRET, bytes(t + "."), utf16));
    assertEquals(Reason.INVALID_PAYLOAD, reject(utf16, h, at(TIMESTAMP)));
  }

  @Test
  void parsesTheBytesThatWereSigned() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    byte[] raw = bytes(body);
    byte[] authenticated =
        Webhooks.authenticateAlert(
            () -> raw, Webhooks.lookup(sign(body, TIMESTAMP, SECRET)), at(TIMESTAMP));
    java.util.Arrays.fill(raw, (byte) ' ');
    AlertEvent alert = Webhooks.parseVerifiedAlert(authenticated);
    assertEquals(Optional.of("alt_000000000000000c"), alert.alertId());
  }

  @Test
  void rejectsNullAlertOptions() {
    assertThrows(ConfigurationException.class, () -> VerifyOptions.alertBuilder().secrets(null));
    assertThrows(ConfigurationException.class, () -> VerifyOptions.alertBuilder().tolerance(null));
  }

  @Test
  void rejectsANegativeTolerance() {
    // Java checks the tolerance when the options are built, before any delivery is verified.
    assertThrows(
        ConfigurationException.class,
        () -> VerifyOptions.alertBuilder().tolerance(Duration.ofSeconds(-1)));
  }

  @Test
  void rejectsAnEmptySecret() {
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    assertThrows(ConfigurationException.class, () -> Webhooks.verifyAlert(bytes(body), h, " "));
    // An unset DIDIT_ALERT_SECRET reaches the receiver as null.
    assertThrows(
        ConfigurationException.class, () -> Webhooks.verifyAlert(bytes(body), h, (String) null));
    assertThrows(
        ConfigurationException.class,
        () -> Webhooks.verifyAlert(bytes(body), h, options(TIMESTAMP).build()));
  }

  @Test
  void keepsUnknownAlertTypesAndDataKeys() {
    String body =
        "{\"alert_id\":\"alt_00000000000000ff\",\"created_at\":1795594600,"
            + "\"data\":{\"event\":\"future_event\",\"label\":\"Thing\",\"value\":\"#7\","
            + "\"new_key\":{\"nested\":[1,2]}},"
            + "\"organization\":{\"id\":\"00000000-0000-4000-8000-000000000001\",\"name\":\"Org\"},"
            + "\"severity\":\"emergency\",\"subtitle\":\"\",\"title\":\"Future\","
            + "\"url\":\"https://business.didit.me/console\",\"webhook_type\":\"alert.future.thing\","
            + "\"new_top_level\":true}";
    AlertEvent alert =
        Webhooks.verifyAlert(bytes(body), sign(body, TIMESTAMP, SECRET), at(TIMESTAMP));
    UnknownAlertEvent unknown = assertInstanceOf(UnknownAlertEvent.class, alert);
    assertEquals("alert.future.thing", unknown.webhookType());
    assertEquals(Optional.of("alt_00000000000000ff"), unknown.alertId());
    assertEquals(Optional.of("emergency"), unknown.severity());
    assertEquals(Optional.of("Org"), unknown.organizationName());
    assertEquals(Optional.of("future_event"), unknown.event());
    TestJson.assertJsonEquals(
        "{\"nested\":[1,2]}", bytes(unknown.data().get("new_key").toString()));
    assertTrue(unknown.payload().get("new_top_level").booleanValue());

    // A known type with an extra data key keeps its class and the key.
    String known = example(BillingAutorefillFailedAlertEvent.TYPE).get("body").textValue();
    String extended =
        known.replace("\"paused\":true", "\"paused\":true,\"retry_on\":\"2026-12-01\"");
    AlertEvent extra =
        Webhooks.verifyAlert(bytes(extended), sign(extended, TIMESTAMP, SECRET), at(TIMESTAMP));
    BillingAutorefillFailedAlertEvent refill =
        assertInstanceOf(BillingAutorefillFailedAlertEvent.class, extra);
    assertEquals(Optional.of(true), refill.paused());
    assertEquals("2026-12-01", refill.data().get("retry_on").textValue());
  }

  @Test
  void gettersNeverThrowOnUnexpectedShapes() {
    AlertEvent odd =
        Webhooks.parseAlert(
            TestJson.parse(
                "{\"webhook_type\":\"alert.billing.autorefill_failed\",\"created_at\":\"soon\","
                    + "\"organization\":\"x\",\"data\":[1],\"alert_id\":{\"a\":1}}"));
    BillingAutorefillFailedAlertEvent refill =
        assertInstanceOf(BillingAutorefillFailedAlertEvent.class, odd);
    assertFalse(refill.isVerified());
    assertEquals(Optional.empty(), refill.createdAt());
    assertEquals(Optional.empty(), refill.alertId());
    assertEquals(Optional.empty(), refill.organizationId());
    assertEquals(Optional.empty(), refill.event());
    assertEquals(Optional.empty(), refill.paused());
    assertEquals(0, refill.data().size());
    assertEquals(Optional.empty(), refill.severity());

    // Scalars of the wrong JSON type are empty too, never coerced.
    AlertEvent scalars =
        Webhooks.parseAlert(
            TestJson.parse(
                "{\"webhook_type\":\"alert.billing.autorefill_failed\",\"alert_id\":true,"
                    + "\"created_at\":1795594511.5,\"severity\":2,\"title\":null,"
                    + "\"subtitle\":false,\"url\":[\"u\"],\"organization\":{\"id\":7},"
                    + "\"data\":{\"paused\":\"false\",\"event\":1,\"label\":true}}"));
    BillingAutorefillFailedAlertEvent typed =
        assertInstanceOf(BillingAutorefillFailedAlertEvent.class, scalars);
    assertEquals(Optional.empty(), typed.alertId());
    assertEquals(Optional.empty(), typed.createdAt());
    assertEquals(Optional.empty(), typed.severity());
    assertEquals(Optional.empty(), typed.title());
    assertEquals(Optional.empty(), typed.subtitle());
    assertEquals(Optional.empty(), typed.url());
    assertEquals(Optional.empty(), typed.organizationId());
    assertEquals(Optional.empty(), typed.paused());
    assertEquals(Optional.empty(), typed.event());
    assertEquals(Optional.empty(), typed.label());

    ServiceRecoveredAlertEvent badTimes =
        assertInstanceOf(
            ServiceRecoveredAlertEvent.class,
            Webhooks.parseAlert(
                TestJson.parse(
                    "{\"webhook_type\":\"alert.service.recovered\",\"data\":"
                        + "{\"started_at\":\"yesterday\",\"resolved_at\":1795594511,"
                        + "\"duration_minutes\":\"15\"}}")));
    assertEquals(Optional.empty(), badTimes.startedAt());
    assertEquals(Optional.empty(), badTimes.resolvedAt());
    assertEquals(Optional.empty(), badTimes.durationMinutes());

    String recordedBody = example(ServiceRecoveredAlertEvent.TYPE).get("body").textValue();
    ObjectNode recorded = (ObjectNode) TestJson.parse(recordedBody);
    ObjectNode data = (ObjectNode) recorded.get("data");
    data.put("started_at", "2026-11-25");
    data.put("resolved_at", "2026-11-25");
    ServiceRecoveredAlertEvent dates =
        assertInstanceOf(ServiceRecoveredAlertEvent.class, Webhooks.parseAlert(recorded));
    assertEquals(Optional.empty(), dates.startedAt());
    assertEquals(Optional.empty(), dates.resolvedAt());

    AlertEvent empty = Webhooks.parseAlert(TestJson.parse("{}"));
    assertInstanceOf(UnknownAlertEvent.class, empty);
    assertEquals("", empty.webhookType());
    assertThrows(
        WebhookVerificationException.class, () -> Webhooks.parseAlert(TestJson.parse("[]")));
  }

  @Test
  void dispatchesOnlyOnAStringWebhookType() {
    // event_type is a verification-webhook alias; it never selects an alert type.
    AlertEvent aliased =
        Webhooks.parseAlert(TestJson.parse("{\"event_type\":\"alert.transaction.held\"}"));
    assertInstanceOf(UnknownAlertEvent.class, aliased);
    assertEquals("", aliased.webhookType());
    AlertEvent notText =
        Webhooks.parseAlert(
            TestJson.parse("{\"webhook_type\":[\"alert.test\"],\"event_type\":\"alert.test\"}"));
    assertInstanceOf(UnknownAlertEvent.class, notText);
    assertEquals("", notText.webhookType());
  }

  @Test
  void verificationVerifierDoesNotAcceptAlerts() {
    // An alert body has no body timestamp, so the verification-webhook verifier rejects it.
    String body = example(TestAlertEvent.TYPE).get("body").textValue();
    Map<String, String> h = sign(body, TIMESTAMP, SECRET);
    assertEquals(
        Reason.MISSING_TIMESTAMP,
        assertThrows(
                WebhookVerificationException.class,
                () -> Webhooks.verify(body, h, WebhooksTest.options(SECRET).build()))
            .reason());
  }
}
