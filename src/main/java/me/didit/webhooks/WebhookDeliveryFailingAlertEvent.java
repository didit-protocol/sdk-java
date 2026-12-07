package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.webhook.delivery_failing}: Deliveries to one of the organization's verification
 * webhook endpoints are failing. Severity {@code warning}.
 */
public final class WebhookDeliveryFailingAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.webhook.delivery_failing";

  WebhookDeliveryFailingAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
