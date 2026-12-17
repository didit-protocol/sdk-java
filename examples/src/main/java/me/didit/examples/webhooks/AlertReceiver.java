package me.didit.examples.webhooks;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import me.didit.errors.WebhookVerificationException;
import me.didit.webhooks.AlertEvent;
import me.didit.webhooks.BillingAutorefillFailedAlertEvent;
import me.didit.webhooks.ServiceDegradedAlertEvent;
import me.didit.webhooks.UnknownAlertEvent;
import me.didit.webhooks.VerificationInReviewAlertEvent;
import me.didit.webhooks.VerifyOptions;
import me.didit.webhooks.Webhooks;

/**
 * An alert webhook receiver (team alerts, not verification results) with only the JDK. Set {@code
 * DIDIT_ALERT_SECRET} to the destination's full signing secret, including {@code whsec_}; without
 * it the receiver does not start. It accepts only {@code POST} and bodies up to 1 MiB, and
 * remembers the last 10,000 alert ids to drop retried deliveries.
 */
public final class AlertReceiver {
  /** Alerts are small; anything larger is refused before it is verified. */
  static final int MAX_BODY_BYTES = 1024 * 1024;

  /** How many handled alert ids are kept for deduplication. */
  static final int MAX_SEEN_IDS = 10_000;

  private AlertReceiver() {}

  public static void main(String[] args) throws IOException {
    String secret = System.getenv("DIDIT_ALERT_SECRET");
    if (secret == null || secret.trim().isEmpty()) {
      System.err.println("Set DIDIT_ALERT_SECRET to the Alert webhook destination's secret.");
      System.exit(1);
      return;
    }
    VerifyOptions options = VerifyOptions.alertBuilder().secret(secret).build();
    Set<String> seen = boundedSet(MAX_SEEN_IDS);
    HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
    server.createContext("/api/didit/alerts", exchange -> receive(exchange, options, seen));
    server.start();
  }

  static void receive(HttpExchange exchange, VerifyOptions options, Set<String> seen)
      throws IOException {
    try {
      if (!"POST".equals(exchange.getRequestMethod())) {
        exchange.getResponseHeaders().set("Allow", "POST");
        exchange.sendResponseHeaders(405, -1);
        return;
      }
      // Read at most one byte more than the limit, so chunked bodies are bounded too.
      byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
      if (body.length > MAX_BODY_BYTES) {
        exchange.sendResponseHeaders(413, -1);
        return;
      }
      AlertEvent alert;
      try {
        alert = Webhooks.verifyAlert(body, exchange.getRequestHeaders(), options);
      } catch (WebhookVerificationException e) {
        // 400, not 401: 401, 403, 404 and 410 mark the destination for reconnection.
        exchange.sendResponseHeaders(400, -1);
        return;
      }
      // Remember only successful deliveries so a failed handler can be retried.
      synchronized (seen) {
        if (!alert.alertId().map(seen::contains).orElse(false)) {
          handle(alert);
          alert.alertId().ifPresent(seen::add);
        }
      }
      exchange.sendResponseHeaders(204, -1);
    } finally {
      exchange.close();
    }
  }

  private static void handle(AlertEvent alert) {
    if (alert instanceof VerificationInReviewAlertEvent) {
      String link = alert.url().map(url -> ": " + url).orElse("");
      System.out.println("Review " + alert.value().orElse("?") + link);
    } else if (alert instanceof BillingAutorefillFailedAlertEvent) {
      boolean paused = ((BillingAutorefillFailedAlertEvent) alert).paused().orElse(false);
      System.out.println("Auto-refill failed, paused=" + paused);
    } else if (alert instanceof ServiceDegradedAlertEvent) {
      ServiceDegradedAlertEvent down = (ServiceDegradedAlertEvent) alert;
      System.out.println(down.serviceName().orElse("?") + " " + down.status().orElse(""));
    } else if (alert instanceof UnknownAlertEvent) {
      System.out.println("Ignoring new alert type " + alert.webhookType());
    }
  }

  /** A thread-safe set that forgets its oldest entry once it holds {@code max} entries. */
  static Set<String> boundedSet(int max) {
    return Collections.synchronizedSet(
        Collections.newSetFromMap(
            new LinkedHashMap<String, Boolean>() {
              private static final long serialVersionUID = 1L;

              @Override
              protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > max;
              }
            }));
  }
}
