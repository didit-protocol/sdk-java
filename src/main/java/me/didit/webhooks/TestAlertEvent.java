package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.test}: Someone clicked Send test on the destination. Severity {@code info}; never
 * retried.
 */
public final class TestAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.test";

  TestAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
