package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.OffsetDateTime;
import java.util.Optional;
import me.didit.core.Conv;

/** {@code wallet.alert.triggered}: a screened wallet's alert opened, reopened or got worse. */
public final class WalletAlertTriggeredEvent extends WebhookEvent {
  /** The {@code webhook_type} of this event. */
  public static final String TYPE = "wallet.alert.triggered";

  WalletAlertTriggeredEvent(ObjectNode json, VerifiedBy verifiedBy) {
    super(json, verifiedBy);
  }

  /**
   * The alert id.
   *
   * @return the alert id
   */
  public Optional<String> alertId() {
    return optional("alert_id", Conv.STRING);
  }

  /**
   * What happened to the alert: {@code opened}, {@code reopened} or {@code worsened}.
   *
   * @return the alert event
   */
  public Optional<String> alertEvent() {
    return optional("alert_event", Conv.STRING);
  }

  /**
   * The review status: {@code OPEN}, {@code UNDER_REVIEW}, {@code ESCALATED} or {@code CLEARED}.
   *
   * @return the alert status
   */
  public Optional<String> alertStatus() {
    return optional("alert_status", Conv.STRING);
  }

  /**
   * What raised the alert: {@code HIGH_WALLET_RISK_SCORE} or {@code SANCTIONS_EXPOSURE}.
   *
   * @return the alert code
   */
  public Optional<String> alertCode() {
    return optional("alert_code", Conv.STRING);
  }

  /**
   * The alert code's English label.
   *
   * @return the alert title
   */
  public Optional<String> alertTitle() {
    return optional("alert_title", Conv.STRING);
  }

  /**
   * The wallet's risk score, 0 to 100.
   *
   * @return the risk score
   */
  public Optional<Long> riskScore() {
    return optional("risk_score", Conv.LONG);
  }

  /**
   * The severity: {@code UNKNOWN}, {@code LOW}, {@code MEDIUM}, {@code HIGH} or {@code CRITICAL}.
   *
   * @return the severity
   */
  public Optional<String> severity() {
    return optional("severity", Conv.STRING);
  }

  /**
   * Whether the screening found sanctions exposure.
   *
   * @return true on a sanctions hit
   */
  public Optional<Boolean> sanctionsHit() {
    return optional("sanctions_hit", Conv.BOOLEAN);
  }

  /**
   * When the alert was last triggered; empty when not known.
   *
   * @return the time
   */
  public Optional<OffsetDateTime> triggeredAt() {
    return optional("triggered_at", Conv.DATE_TIME);
  }

  /**
   * The screened address id.
   *
   * @return the screened address id
   */
  public Optional<String> screenedAddressId() {
    return optional("screened_address_id", Conv.STRING);
  }

  /**
   * The wallet address, as it was screened.
   *
   * @return the wallet address
   */
  public Optional<String> walletAddress() {
    return optional("wallet_address", Conv.STRING);
  }

  /**
   * The chain of the wallet.
   *
   * @return the blockchain
   */
  public Optional<String> blockchain() {
    return optional("blockchain", Conv.STRING);
  }

  /**
   * The wallet's main risk category; empty when the screening named none.
   *
   * @return the dominant risk category
   */
  public Optional<String> dominantRiskCategory() {
    return optional("dominant_risk_category", Conv.STRING);
  }

  /**
   * Whether ongoing monitoring is on for the address.
   *
   * @return true when monitored
   */
  public Optional<Boolean> ongoingMonitoring() {
    return optional("ongoing_monitoring", Conv.BOOLEAN);
  }

  /**
   * Where the last screening came from: {@code API}, {@code MANUAL}, {@code TRANSACTION} or {@code
   * MONITORING}.
   *
   * @return the screening source
   */
  public Optional<String> screeningSource() {
    return optional("screening_source", Conv.STRING);
  }

  /**
   * The transaction the wallet was screened for; empty outside transactions.
   *
   * @return the transaction id
   */
  public Optional<String> transactionId() {
    return optional("transaction_id", Conv.STRING);
  }
}
