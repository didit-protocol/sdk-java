package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.billing.bank_connections_ending}: Ongoing bank connections end at 20:00 UTC on the
 * month's last day unless the coming month is paid: sent as the warning, the reminder the day
 * before, and once they end. Severity {@code critical}. Until they end {@link #label()} is {@code
 * Deadline}; afterwards it is {@code Ended on}.
 */
public final class BillingBankConnectionsEndingAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.billing.bank_connections_ending";

  BillingBankConnectionsEndingAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
