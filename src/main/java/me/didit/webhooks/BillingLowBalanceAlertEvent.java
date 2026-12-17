package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.billing.low_balance}: The organization's balance dropped below its threshold.
 * Severity {@code warning}.
 */
public final class BillingLowBalanceAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.billing.low_balance";

  BillingLowBalanceAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
