package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code alert.business_verification.in_review}: A business verification needs manual review.
 * Severity {@code warning}.
 */
public final class BusinessVerificationInReviewAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.business_verification.in_review";

  BusinessVerificationInReviewAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }
}
