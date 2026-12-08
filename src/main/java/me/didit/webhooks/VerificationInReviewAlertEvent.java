package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.verification.in_review}: A verification was completed and flagged for manual review.
 * Severity {@code warning}.
 */
public final class VerificationInReviewAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.verification.in_review";

  VerificationInReviewAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
