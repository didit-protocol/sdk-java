package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.service.recovered}: A service that was degraded or down is back to normal. Severity
 * {@code info}.
 */
public final class ServiceRecoveredAlertEvent extends ServiceStatusAlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.service.recovered";

  ServiceRecoveredAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
