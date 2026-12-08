package me.didit.examples.webhooks;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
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
 * DIDIT_ALERT_SECRET} to the destination's full signing secret, including {@code whsec_}.
 */
public final class AlertReceiver {
  private AlertReceiver() {}

  public static void main(String[] args) throws IOException {
    VerifyOptions options = VerifyOptions.of(System.getenv("DIDIT_ALERT_SECRET"));
    HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
    server.createContext(
        "/api/didit/alerts",
        exchange -> {
          byte[] body = exchange.getRequestBody().readAllBytes();
          int status;
          try {
            AlertEvent alert =
                Webhooks.verifyAlert(body, exchange.getRequestHeaders()::getFirst, options);
            // Retries carry the same alertId(): skip one you already handled.
            if (alert instanceof VerificationInReviewAlertEvent) {
              System.out.println("Review " + alert.value().orElse("?") + ": " + alert.url());
            } else if (alert instanceof BillingAutorefillFailedAlertEvent) {
              boolean paused = ((BillingAutorefillFailedAlertEvent) alert).paused().orElse(false);
              System.out.println("Auto-refill failed, paused=" + paused);
            } else if (alert instanceof ServiceDegradedAlertEvent) {
              ServiceDegradedAlertEvent down = (ServiceDegradedAlertEvent) alert;
              System.out.println(down.serviceName().orElse("?") + " " + down.status().orElse(""));
            } else if (alert instanceof UnknownAlertEvent) {
              System.out.println("Ignoring new alert type " + alert.webhookType());
            }
            status = 204;
          } catch (WebhookVerificationException e) {
            // 400, not 401: 401, 403, 404 and 410 mark the destination for reconnection.
            status = 400;
          }
          exchange.sendResponseHeaders(status, -1);
          exchange.close();
        });
    server.start();
  }
}
