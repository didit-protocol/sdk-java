package me.didit.webhooks;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import me.didit.core.Json;
import me.didit.testing.TestJson;
import org.junit.jupiter.api.Test;

/** Throwaway audit probe: records what the code does, asserts nothing. */
final class AuditProbeTest {
  private static final String TYPE = "wallet.alert.triggered";
  private static final VerifyOptions OPTIONS = WebhooksTest.options(WebhooksTest.SECRET).build();
  private final StringBuilder out = new StringBuilder();

  private void run(String label, Callable<Object> action) {
    long start = System.nanoTime();
    String result;
    try {
      result = String.valueOf(action.call());
    } catch (Throwable t) {
      result = "THROWS " + t.getClass().getName() + ": " + t.getMessage();
    }
    long ms = (System.nanoTime() - start) / 1_000_000;
    out.append(label).append(" => ").append(result).append("  [").append(ms).append(" ms]\n");
  }

  private static String body(String type, String fields) {
    return WebhooksTest.body(type, WebhooksTest.NOW, fields);
  }

  private static Map<String, String> sign(String body) {
    return WebhooksTest.sign(body, WebhooksTest.SECRET);
  }

  private static WalletAlertTriggeredEvent wallet(String fields) {
    String body = body(TYPE, fields);
    return (WalletAlertTriggeredEvent) Webhooks.verify(body, sign(body), OPTIONS);
  }

  private static Map<String, String> v2Only(String canonicalSource) {
    Map<String, String> h = new LinkedHashMap<>();
    h.put(
        "X-Signature-V2",
        Webhooks.hmac(
            WebhooksTest.SECRET,
            Webhooks.canonicalJson(canonicalSource).getBytes(StandardCharsets.UTF_8)));
    return h;
  }

  @Test
  void probe() throws Exception {
    // 1. triggered_at strings that contain a colon.
    for (String text :
        new String[] {
          "not:a:date",
          ":",
          "12:00",
          "2026-12-03T09:00:00",
          "2026-12-03 09:00:00+00:00",
          " 2026-12-03T09:00:00Z ",
          "2026-02-30T10:00:00Z",
          "2026-12-03T24:00:00Z",
          "2026-12-03T23:59:60Z",
          "+999999999-12-31T23:59:59.999999999-18:00",
          "2026-12-03T09:00:00.123456+00:00",
          "2026-12-03",
          "2026-12-03T",
          "1764752400"
        }) {
      run(
          "triggered_at \"" + text + "\"",
          () -> wallet(",\"triggered_at\":\"" + text + "\"").triggeredAt());
    }

    // 2. Unverified parse with non-finite numbers on the base getters.
    run(
        "parseEvent created_at=NaN createdAt()",
        () -> {
          ObjectNode p = (ObjectNode) TestJson.parse(body(TYPE, ""));
          p.put("created_at", Double.NaN);
          return Webhooks.parseEvent(p).createdAt();
        });
    run(
        "parseEvent status.updated workflow_version=Infinity workflowVersion()",
        () -> {
          ObjectNode p = (ObjectNode) TestJson.parse(body("status.updated", ""));
          p.put("workflow_version", Double.POSITIVE_INFINITY);
          return ((SessionEvent) Webhooks.parseEvent(p)).workflowVersion();
        });
    run(
        "parseEvent wallet risk_score=NaN riskScore()",
        () -> {
          ObjectNode p = (ObjectNode) TestJson.parse(body(TYPE, ""));
          p.put("risk_score", Double.NaN);
          return ((WalletAlertTriggeredEvent) Webhooks.parseEvent(p)).riskScore();
        });
    run(
        "parseEvent wallet risk_score=Float.NaN riskScore()",
        () -> {
          ObjectNode p = (ObjectNode) TestJson.parse(body(TYPE, ""));
          p.put("risk_score", Float.NaN);
          return ((WalletAlertTriggeredEvent) Webhooks.parseEvent(p)).riskScore();
        });

    // 3. verifyParsed with non-finite numbers.
    run(
        "verifyParsed wallet risk_score=Infinity",
        () -> {
          String b = body(TYPE, ",\"risk_score\":92");
          ObjectNode p = (ObjectNode) TestJson.parse(b);
          p.put("risk_score", Double.POSITIVE_INFINITY);
          return Webhooks.verifyParsed(p, sign(b), OPTIONS);
        });

    // 4. verifyParsed with a map of doubles and floats.
    run(
        "verifyParsed map risk_score=Float 92.0f created_at=Double",
        () -> {
          String b = body(TYPE, ",\"risk_score\":92");
          Map<String, Object> m = new LinkedHashMap<>();
          TestJson.parse(b).properties().forEach(e -> m.put(e.getKey(), e.getValue()));
          m.put("risk_score", 92.0f);
          m.put("created_at", (double) WebhooksTest.NOW);
          JsonNode n = Json.toNode(m);
          WalletAlertTriggeredEvent e =
              (WalletAlertTriggeredEvent) Webhooks.verifyParsed(n, sign(b), OPTIONS);
          return e.verifiedBy() + " score=" + e.riskScore() + " created=" + e.createdAt();
        });

    // 5. V2-only, re-encoded whole numbers and rounding.
    for (String token :
        new String[] {
          "92.0",
          "92.000000000000001",
          "92.5",
          "1e-400",
          "1e400",
          "1e-100000000",
          "1e100000000",
          "-0.0",
          "9007199254740993.0",
          "4611686018427387904.0"
        }) {
      run(
          "V2-only raw verify risk_score " + token + " (signed as 92)",
          () -> {
            String signed = body(TYPE, ",\"risk_score\":92");
            String sent = body(TYPE, ",\"risk_score\":" + token);
            Map<String, String> h = v2Only(signed);
            WalletAlertTriggeredEvent e = (WalletAlertTriggeredEvent) Webhooks.verify(sent, h, OPTIONS);
            return e.verifiedBy() + " score=" + e.riskScore();
          });
      run(
          "V2-only raw verify risk_score " + token + " (signed as sent)",
          () -> {
            String sent = body(TYPE, ",\"risk_score\":" + token);
            Map<String, String> h = v2Only(sent);
            WalletAlertTriggeredEvent e = (WalletAlertTriggeredEvent) Webhooks.verify(sent, h, OPTIONS);
            return e.verifiedBy() + " score=" + e.riskScore();
          });
    }

    // 6. V2 match that fails the whole-number check, with the Simple signature allowed.
    run(
        "V2 rounding + allowSimple",
        () -> {
          String signed = body(TYPE, ",\"risk_score\":92");
          String sent = body(TYPE, ",\"risk_score\":92.000000000000001");
          Map<String, String> h = sign(signed);
          h.remove("X-Signature");
          VerifyOptions o = WebhooksTest.options(WebhooksTest.SECRET).allowSimple(true).build();
          WebhookEvent e = Webhooks.verify(sent, h, o);
          return e.verifiedBy() + " bodyAuth=" + e.isBodyAuthenticated();
        });

    // 7. Alert getters.
    for (String token : new String[] {"15", "15.0", "1.5e1", "15.5", "\"15\"", "1e100000000"}) {
      run(
          "parseAlert duration_minutes " + token,
          () ->
              ((ServiceStatusAlertEvent)
                      Webhooks.parseAlert(
                          TestJson.parse(
                              "{\"webhook_type\":\"alert.service.recovered\",\"created_at\":"
                                  + token
                                  + ",\"data\":{\"duration_minutes\":"
                                  + token
                                  + ",\"started_at\":\"2026-12-03T09:00:00Z\","
                                  + "\"resolved_at\":\"2026-12-03\"}}")))
                  .durationMinutes());
    }
    run(
        "parseAlert started_at/resolved_at",
        () -> {
          ServiceStatusAlertEvent e =
              (ServiceStatusAlertEvent)
                  Webhooks.parseAlert(
                      TestJson.parse(
                          "{\"webhook_type\":\"alert.service.recovered\",\"data\":{"
                              + "\"started_at\":\"2026-12-03T09:00:00Z\","
                              + "\"resolved_at\":\"2026-12-03 09:30:00\"}}"));
          return e.startedAt() + " / " + e.resolvedAt();
        });

    // 8. toString and envelope getters on the new event.
    run("wallet toString", () -> wallet(",\"risk_score\":92").toString());
    run(
        "wallet all coercion probes",
        () -> {
          WalletAlertTriggeredEvent e =
              wallet(
                  ",\"alert_event\":1,\"alert_status\":false,\"alert_code\":2,\"alert_title\":3,"
                      + "\"screened_address_id\":4,\"wallet_address\":5,\"blockchain\":6,"
                      + "\"dominant_risk_category\":7,\"screening_source\":8,\"transaction_id\":9");
          return e.alertEvent()
              + " "
              + e.alertStatus()
              + " "
              + e.alertCode()
              + " "
              + e.alertTitle()
              + " "
              + e.screenedAddressId()
              + " "
              + e.walletAddress()
              + " "
              + e.blockchain()
              + " "
              + e.dominantRiskCategory()
              + " "
              + e.screeningSource()
              + " "
              + e.transactionId();
        });

    Files.write(Paths.get("/tmp/probe/out.txt"), out.toString().getBytes(StandardCharsets.UTF_8));
  }
}
