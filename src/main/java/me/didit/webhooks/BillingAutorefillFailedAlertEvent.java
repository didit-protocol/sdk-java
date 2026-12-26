package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Optional;
import me.didit.core.Conv;

/**
 * {@code alert.billing.autorefill_failed}: an automatic top-up of the balance failed because the
 * card was declined. Severity {@code critical}.
 */
public final class BillingAutorefillFailedAlertEvent extends AlertEvent {
  /** The {@code webhook_type} of this alert. */
  public static final String TYPE = "alert.billing.autorefill_failed";

  BillingAutorefillFailedAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }

  /**
   * {@code data.paused}: whether automatic top-ups are paused until the card is updated.
   *
   * @return the flag
   */
  public Optional<Boolean> paused() {
    return dataField("paused", Conv.BOOLEAN);
  }
}
