package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.service.degraded}: A service the organization uses is degraded or down. Severity
 * {@code critical}.
 */
public final class ServiceDegradedAlertEvent extends ServiceStatusAlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.service.degraded";

  ServiceDegradedAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
