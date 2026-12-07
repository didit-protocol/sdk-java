package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.billing.backup_card_charged}: An automatic charge was declined on one card and paid
 * with a backup card. Severity {@code warning}.
 */
public final class BillingBackupCardChargedAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.billing.backup_card_charged";

  BillingBackupCardChargedAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
