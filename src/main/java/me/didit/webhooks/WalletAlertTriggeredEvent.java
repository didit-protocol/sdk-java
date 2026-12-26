package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.OffsetDateTime;
import java.util.Optional;
import me.didit.core.Conv;

/**
 * {@code wallet.alert.triggered}: a screened wallet's alert opened, reopened or got worse.
 *
 * <p>A field that is absent, null or malformed is empty, and values this version does not know are
 * kept as sent.
 */
public final class WalletAlertTriggeredEvent extends WebhookEvent {
  /** The {@code webhook_type} of this event. */
  public static final String TYPE = "wallet.alert.triggered";

  WalletAlertTriggeredEvent(ObjectNode json, VerifiedBy verifiedBy) {
    super(json, verifiedBy);
  }

  @Override
  boolean wholeNumbersSurviveSigning() {
    return super.wholeNumbersSurviveSigning() && survivesSigning(json, "risk_score");
  }

  /**
   * The alert id.
   *
   * @return the id
   */
  public Optional<String> alertId() {
    return AlertEvent.lenient(json, "alert_id", Conv.STRING);
  }

  /**
   * What happened to the alert: {@code opened}, {@code reopened} or {@code worsened}.
   *
   * @return the change
   */
  public Optional<String> alertEvent() {
    return AlertEvent.lenient(json, "alert_event", Conv.STRING);
  }

  /**
   * The alert's review status: {@code OPEN}, {@code UNDER_REVIEW}, {@code ESCALATED} or {@code
   * CLEARED}.
   *
   * @return the review status
   */
  public Optional<String> alertStatus() {
    return AlertEvent.lenient(json, "alert_status", Conv.STRING);
  }

  /**
   * What raised the alert: {@code HIGH_WALLET_RISK_SCORE} or {@code SANCTIONS_EXPOSURE}.
   *
   * @return the code
   */
  public Optional<String> alertCode() {
    return AlertEvent.lenient(json, "alert_code", Conv.STRING);
  }

  /**
   * The alert code's English label.
   *
   * @return the label
   */
  public Optional<String> alertTitle() {
    return AlertEvent.lenient(json, "alert_title", Conv.STRING);
  }

  /**
   * The wallet's risk score, 0 to 100.
   *
   * @return the score
   */
  public Optional<Long> riskScore() {
    return AlertEvent.lenient(json, "risk_score", Conv.LONG);
  }

  /**
   * The severity: {@code UNKNOWN}, {@code LOW}, {@code MEDIUM}, {@code HIGH} or {@code CRITICAL}.
   *
   * @return the severity
   */
  public Optional<String> severity() {
    return AlertEvent.lenient(json, "severity", Conv.STRING);
  }

  /**
   * Whether the screening found sanctions exposure.
   *
   * @return true for a sanctions hit
   */
  public Optional<Boolean> sanctionsHit() {
    return AlertEvent.lenient(json, "sanctions_hit", Conv.BOOLEAN);
  }

  /**
   * When the screening that triggered the alert ran.
   *
   * @return the time; empty when unknown
   */
  public Optional<OffsetDateTime> triggeredAt() {
    return AlertEvent.lenient(json, "triggered_at", Conv.DATE_TIME);
  }

  /**
   * The screened address id.
   *
   * @return the id
   */
  public Optional<String> screenedAddressId() {
    return AlertEvent.lenient(json, "screened_address_id", Conv.STRING);
  }

  /**
   * The wallet address, as it was screened.
   *
   * @return the address
   */
  public Optional<String> walletAddress() {
    return AlertEvent.lenient(json, "wallet_address", Conv.STRING);
  }

  /**
   * The blockchain, for example {@code BASE}.
   *
   * @return the blockchain
   */
  public Optional<String> blockchain() {
    return AlertEvent.lenient(json, "blockchain", Conv.STRING);
  }

  /**
   * The wallet's main risk category.
   *
   * @return the category; empty when the screening named none
   */
  public Optional<String> dominantRiskCategory() {
    return AlertEvent.lenient(json, "dominant_risk_category", Conv.STRING);
  }

  /**
   * Whether ongoing monitoring is on for the address.
   *
   * @return true when the address is monitored
   */
  public Optional<Boolean> ongoingMonitoring() {
    return AlertEvent.lenient(json, "ongoing_monitoring", Conv.BOOLEAN);
  }

  /**
   * Where the last screening of the address came from: {@code API}, {@code MANUAL}, {@code
   * TRANSACTION} or {@code MONITORING}.
   *
   * @return the source
   */
  public Optional<String> screeningSource() {
    return AlertEvent.lenient(json, "screening_source", Conv.STRING);
  }

  /**
   * The transaction the wallet was screened for.
   *
   * @return the id; empty outside transactions
   */
  public Optional<String> transactionId() {
    return AlertEvent.lenient(json, "transaction_id", Conv.STRING);
  }
}
