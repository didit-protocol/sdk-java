package me.didit.webhooks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import me.didit.errors.WebhookVerificationException;
import me.didit.errors.WebhookVerificationException.Reason;
import me.didit.testing.TestJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** {@code wallet.alert.triggered} and the exact whole-number rule shared by the seven SDKs. */
final class WalletAlertWebhookTest {
  private static final String TYPE = "wallet.alert.triggered";
  private static final VerifyOptions OPTIONS = WebhooksTest.options(WebhooksTest.SECRET).build();

  // The fields service-didit-verification sends; synthetic ids and address.
  private static final String FIELDS =
      ",\"alert_id\":\"aaaaaaaa-0000-4000-8000-000000000001\",\"alert_event\":\"opened\","
          + "\"alert_status\":\"OPEN\",\"alert_code\":\"SANCTIONS_EXPOSURE\","
          + "\"alert_title\":\"Sanctions exposure\",\"risk_score\":92,\"severity\":\"CRITICAL\","
          + "\"sanctions_hit\":true,\"triggered_at\":\"2026-12-03T09:00:00.123456+00:00\","
          + "\"screened_address_id\":\"bbbbbbbb-0000-4000-8000-000000000001\","
          + "\"wallet_address\":\"0x1111111111111111111111111111111111111111\","
          + "\"blockchain\":\"BASE\",\"dominant_risk_category\":\"sanctions\","
          + "\"ongoing_monitoring\":true,\"screening_source\":\"TRANSACTION\","
          + "\"transaction_id\":\"cccccccc-0000-4000-8000-000000000001\"";

  private static String body(String type, String fields) {
    return WebhooksTest.body(type, WebhooksTest.NOW, fields);
  }

  private static Map<String, String> sign(String body) {
    return WebhooksTest.sign(body, WebhooksTest.SECRET);
  }

  private static WebhookEvent receive(String type, String fields) {
    String body = body(type, fields);
    return Webhooks.verify(body, sign(body), OPTIONS);
  }

  private static WalletAlertTriggeredEvent receiveAlert(String fields) {
    return assertInstanceOf(WalletAlertTriggeredEvent.class, receive(TYPE, fields));
  }

  private static Reason rejectParsed(String body, Map<String, String> headers) {
    return assertThrows(
            WebhookVerificationException.class,
            () -> Webhooks.verifyParsed(TestJson.parse(body), headers, OPTIONS))
        .reason();
  }

  private static void assertEveryField(WebhookEvent event) {
    WalletAlertTriggeredEvent e = assertInstanceOf(WalletAlertTriggeredEvent.class, event);
    assertEquals(TYPE, e.webhookType());
    assertEquals(Optional.of("e-1"), e.eventId());
    assertTrue(e.isBodyAuthenticated());
    assertEquals(Optional.of("aaaaaaaa-0000-4000-8000-000000000001"), e.alertId());
    assertEquals(Optional.of("opened"), e.alertEvent());
    assertEquals(Optional.of("OPEN"), e.alertStatus());
    assertEquals(Optional.of("SANCTIONS_EXPOSURE"), e.alertCode());
    assertEquals(Optional.of("Sanctions exposure"), e.alertTitle());
    assertEquals(Optional.of(92L), e.riskScore());
    assertEquals(Optional.of("CRITICAL"), e.severity());
    assertEquals(Optional.of(true), e.sanctionsHit());
    assertEquals(Optional.of(OffsetDateTime.parse("2026-12-03T09:00:00.123456Z")), e.triggeredAt());
    assertEquals(Optional.of("bbbbbbbb-0000-4000-8000-000000000001"), e.screenedAddressId());
    assertEquals(Optional.of("0x1111111111111111111111111111111111111111"), e.walletAddress());
    assertEquals(Optional.of("BASE"), e.blockchain());
    assertEquals(Optional.of("sanctions"), e.dominantRiskCategory());
    assertEquals(Optional.of(true), e.ongoingMonitoring());
    assertEquals(Optional.of("TRANSACTION"), e.screeningSource());
    assertEquals(Optional.of("cccccccc-0000-4000-8000-000000000001"), e.transactionId());
  }

  @Test
  void parsesEveryFieldOfASignedDelivery() {
    String body = body(TYPE, FIELDS);
    WebhookEvent raw = Webhooks.verify(body, sign(body), OPTIONS);
    assertEquals(VerifiedBy.SIGNATURE, raw.verifiedBy());
    assertEveryField(raw);
    WebhookEvent parsed = Webhooks.verifyParsed(TestJson.parse(body), sign(body), OPTIONS);
    assertEquals(VerifiedBy.SIGNATURE_V2, parsed.verifiedBy());
    assertEveryField(parsed);
  }

  @Test
  void keepsNullsAndValuesThisVersionDoesNotKnow() {
    WalletAlertTriggeredEvent e =
        receiveAlert(
            ",\"alert_event\":\"future_event\",\"alert_status\":\"FUTURE_STATUS\","
                + "\"alert_code\":\"FUTURE_CODE\",\"severity\":\"FUTURE_SEVERITY\","
                + "\"screening_source\":\"FUTURE_SOURCE\",\"triggered_at\":null,"
                + "\"dominant_risk_category\":null,\"transaction_id\":null");
    assertEquals(Optional.of("future_event"), e.alertEvent());
    assertEquals(Optional.of("FUTURE_STATUS"), e.alertStatus());
    assertEquals(Optional.of("FUTURE_CODE"), e.alertCode());
    assertEquals(Optional.of("FUTURE_SEVERITY"), e.severity());
    assertEquals(Optional.of("FUTURE_SOURCE"), e.screeningSource());
    assertEquals(Optional.empty(), e.triggeredAt());
    assertEquals(Optional.empty(), e.dominantRiskCategory());
    assertEquals(Optional.empty(), e.transactionId());
    assertTrue(e._json().get("triggered_at").isNull());
  }

  @Test
  void malformedAndMissingFieldsAreEmptyAndKeptInThePayload() {
    WalletAlertTriggeredEvent e =
        receiveAlert(
            ",\"alert_id\":[\"x\"],\"risk_score\":\"high\",\"sanctions_hit\":1,"
                + "\"triggered_at\":\"invalid\"");
    assertEquals(Optional.empty(), e.alertId());
    assertEquals(Optional.empty(), e.riskScore());
    assertEquals(Optional.empty(), e.sanctionsHit());
    assertEquals(Optional.empty(), e.triggeredAt());
    assertEquals(Optional.empty(), e.walletAddress());
    assertEquals("high", e._json().get("risk_score").textValue());
  }

  @Test
  void doesNotCoerceScalarsOfTheWrongJsonType() {
    WalletAlertTriggeredEvent e =
        receiveAlert(
            ",\"alert_id\":42,\"severity\":true,\"risk_score\":\"92\","
                + "\"sanctions_hit\":\"false\",\"ongoing_monitoring\":\"true\"");
    assertEquals(Optional.empty(), e.alertId());
    assertEquals(Optional.empty(), e.severity());
    assertEquals(Optional.empty(), e.riskScore());
    assertEquals(Optional.empty(), e.sanctionsHit());
    assertEquals(Optional.empty(), e.ongoingMonitoring());
    assertEquals("92", e._json().get("risk_score").textValue());
  }

  @ParameterizedTest
  @ValueSource(strings = {"9223372036854775807", "1764752400", "1764752400.9", "true", "{}"})
  void aTriggeredAtThatIsNotAStringIsEmpty(String token) {
    assertEquals(Optional.empty(), receiveAlert(",\"triggered_at\":" + token).triggeredAt());
  }

  @Test
  void doesNotAssumeMidnightForADateWithoutATime() {
    WalletAlertTriggeredEvent e = receiveAlert(",\"triggered_at\":\"2026-12-03\"");
    assertEquals(Optional.empty(), e.triggeredAt());
  }

  @Test
  void ignoresNonFiniteNumbersFromAFrameworkParser() {
    ObjectNode payload = (ObjectNode) TestJson.parse(body(TYPE, FIELDS));
    payload.put("risk_score", Double.POSITIVE_INFINITY);
    WalletAlertTriggeredEvent event =
        assertInstanceOf(WalletAlertTriggeredEvent.class, Webhooks.parseEvent(payload));
    assertEquals(Optional.empty(), event.riskScore());

    payload.put("webhook_type", "alert.test");
    payload.put("created_at", Float.NaN);
    assertEquals(Optional.empty(), Webhooks.parseAlert(payload).createdAt());
  }

  @Test
  void rejectsATamperedBody() {
    String body = body(TYPE, FIELDS);
    String tampered = body.replace("\"risk_score\":92", "\"risk_score\":1");
    assertNotEquals(body, tampered);
    assertEquals(Reason.INVALID_SIGNATURE, WebhooksTest.reject(tampered, sign(body), OPTIONS));
  }

  @Test
  void aSimilarTypeStaysUnknown() {
    UnknownEvent e = assertInstanceOf(UnknownEvent.class, receive("wallet.alert.future", FIELDS));
    assertEquals(92, e.payload().get("risk_score").intValue());
  }

  @ParameterizedTest
  @ValueSource(strings = {"92.0", "9.2e1", "920e-1"})
  void readsAReencodedWholeScore(String token) {
    // Signed as Didit sends it, then re-encoded by middleware.
    String body = body(TYPE, FIELDS);
    String reencoded = body.replace("\"risk_score\":92", "\"risk_score\":" + token);
    assertNotEquals(body, reencoded);
    for (WebhookEvent event :
        new WebhookEvent[] {
          Webhooks.verify(reencoded, sign(body), OPTIONS),
          Webhooks.verifyParsed(TestJson.parse(reencoded), sign(body), OPTIONS)
        }) {
      assertEquals(VerifiedBy.SIGNATURE_V2, event.verifiedBy());
      assertEveryField(event);
    }
  }

  @Test
  void readsADoubleFromAFrameworkParser() {
    String body = body(TYPE, FIELDS);
    Map<String, Object> payload = new LinkedHashMap<>();
    TestJson.parse(body).properties().forEach(e -> payload.put(e.getKey(), e.getValue()));
    payload.put("risk_score", 92.0);
    JsonNode json = me.didit.core.Json.toNode(payload);
    assertEveryField(Webhooks.verifyParsed(json, sign(body), OPTIONS));
  }

  @ParameterizedTest
  @CsvSource({
    "92, 92",
    "92.0, 92",
    "9.2E+1, 92",
    "920e-1, 92",
    "92.000000000000000000000, 92",
    "-92.0, -92",
    "0.0, 0",
    "-0.0, 0",
    "0e999999999, 0",
    "9007199254740993.0, 9007199254740993",
    "9223372036854775807.0, 9223372036854775807",
    "9.223372036854775807e18, 9223372036854775807",
    "-9223372036854775808.0, -9223372036854775808",
  })
  void readsAnExactlyWholeNumber(String token, long expected) {
    assertEquals(Optional.of(expected), receiveRaw(token).riskScore());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "92.5",
        "92.000000000000001",
        "9.21e1",
        "1e-1",
        "9223372036854775808",
        "9223372036854775808.0",
        "-9223372036854775809.0",
        "1e19",
        "1e100000000",
        "1e-100000000"
      })
  void neverRoundsAFractionOrAnOutOfRangeNumber(String token) {
    WalletAlertTriggeredEvent e = receiveRaw(token);
    assertTimeoutPreemptively(
        Duration.ofSeconds(5), () -> assertEquals(Optional.empty(), e.riskScore()));
  }

  /** Signs the exact bytes only, as {@code X-Signature} does. */
  private static WalletAlertTriggeredEvent receiveRaw(String score) {
    String body = body(TYPE, ",\"risk_score\":" + score);
    String signature = Webhooks.hmac(WebhooksTest.SECRET, body.getBytes(StandardCharsets.UTF_8));
    WebhookEvent event = Webhooks.verify(body, Map.of("X-Signature", signature), OPTIONS);
    assertEquals(VerifiedBy.SIGNATURE, event.verifiedBy());
    return assertInstanceOf(WalletAlertTriggeredEvent.class, event);
  }

  @ParameterizedTest
  @CsvSource({
    "92, 92.000000000000001",
    "9007199254740992, 9007199254740993.0",
    "9223372036854775808, 9223372036854775807.0",
  })
  void rejectsAScoreTheCanonicalSignatureRounds(String signed, String token) {
    String body = body(TYPE, ",\"risk_score\":" + signed);
    String changed = body(TYPE, ",\"risk_score\":" + token);
    assertEquals(Webhooks.canonicalJson(body), Webhooks.canonicalJson(changed));
    assertEquals(Reason.INVALID_SIGNATURE, rejectParsed(changed, sign(body)));
    assertEquals(Reason.INVALID_SIGNATURE, WebhooksTest.reject(changed, sign(body), OPTIONS));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "status.updated|\"workflow_version\":%s",
        "bank.connection.consent_expiring|\"days_left\":%s",
        "bank.connection.renewed|\"consent_version\":%s",
        "bank.data.updated|\"accounts\":[{\"added\":%s}]",
        "bank.data.updated|\"accounts\":[{\"modified\":%s}]",
        "bank.data.updated|\"accounts\":[{\"removed\":%s}]",
      })
  void theCanonicalCheckCoversEveryWholeNumberField(String type, String field) {
    String whole = body(type, "," + field.replace("%s", "3.0"));
    assertEquals(
        VerifiedBy.SIGNATURE_V2,
        Webhooks.verifyParsed(TestJson.parse(whole), sign(whole), OPTIONS).verifiedBy());
    String rounded = body(type, "," + field.replace("%s", "3.0000000000000001"));
    assertEquals(Reason.INVALID_SIGNATURE, rejectParsed(rounded, sign(rounded)));
  }

  @Test
  void theCanonicalCheckCoversTheEnvelopeAndLeavesOtherDecimalsAlone() {
    ObjectNode payload = (ObjectNode) TestJson.parse(body("transaction.created", ""));
    payload.set("score", TestJson.parse("12.0000000000000001"));
    assertEquals(
        VerifiedBy.SIGNATURE_V2,
        Webhooks.verifyParsed(payload, sign(payload.toString()), OPTIONS).verifiedBy());
    payload.set("created_at", TestJson.parse("3.0000000000000001"));
    assertEquals(
        Reason.INVALID_SIGNATURE, rejectParsed(payload.toString(), sign(payload.toString())));
  }

  @Test
  void otherEventsReadWholeNumbersTheSameWay() {
    SessionEvent whole =
        assertInstanceOf(
            SessionEvent.class, receive("status.updated", ",\"workflow_version\":3.0"));
    assertEquals(Optional.of(3L), whole.workflowVersion());
    SessionEvent fraction =
        assertInstanceOf(
            SessionEvent.class, receive("status.updated", ",\"workflow_version\":3.5"));
    assertEquals(Optional.empty(), fraction.workflowVersion());
    WebhookEvent created =
        Webhooks.parseEvent(TestJson.parse("{\"timestamp\":1.5,\"created_at\":1800000000.0}"));
    assertEquals(Optional.empty(), created.timestamp());
    assertEquals(Optional.of(1_800_000_000L), created.createdAt());
    assertEquals(
        Optional.empty(), Webhooks.parseEvent(TestJson.parse("{\"created_at\":1.5}")).createdAt());

    ServiceStatusAlertEvent alert =
        assertInstanceOf(
            ServiceStatusAlertEvent.class,
            Webhooks.parseAlert(
                TestJson.parse(
                    "{\"webhook_type\":\"alert.service.recovered\",\"created_at\":1800000000.0,"
                        + "\"data\":{\"duration_minutes\":1.5e1}}")));
    assertEquals(Optional.of(1_800_000_000L), alert.createdAt());
    assertEquals(Optional.of(15L), alert.durationMinutes());
  }
}
