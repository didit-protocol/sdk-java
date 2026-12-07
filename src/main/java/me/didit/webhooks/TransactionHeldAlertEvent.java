package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.transaction.held}: Transaction monitoring rules flagged a transaction for review.
 * Severity {@code warning}.
 */
public final class TransactionHeldAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.transaction.held";

  TransactionHeldAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
