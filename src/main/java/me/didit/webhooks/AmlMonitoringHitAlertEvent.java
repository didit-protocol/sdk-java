package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.aml.monitoring_hit}: Ongoing AML monitoring found a new hit. Severity {@code
 * warning}.
 */
public final class AmlMonitoringHitAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.aml.monitoring_hit";

  AmlMonitoringHitAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
