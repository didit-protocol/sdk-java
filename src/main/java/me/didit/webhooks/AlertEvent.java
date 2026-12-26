package me.didit.webhooks;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Optional;
import me.didit.core.Conv;
import me.didit.core.Json;
import me.didit.errors.UnexpectedResponseException;

/**
 * A team alert delivered to an Alert webhook destination (DESIGN 9.5). Check the concrete type with
 * {@code instanceof} (or Kotlin's {@code when}); unknown alert types arrive as {@link
 * UnknownAlertEvent}.
 *
 * <p>Alerts are not verification webhooks: get them from {@link Webhooks#verifyAlert}, never from
 * {@link Webhooks#verify}. Every getter is lenient: a field that is absent, null or of another JSON
 * type is empty (a text getter reads only JSON strings, a number getter only whole numbers, a flag
 * only {@code true} or {@code false}), and {@link #_json()} returns the whole payload, so new alert
 * types and {@code data} keys never break a receiver.
 */
public abstract class AlertEvent {
  /** The payload, owned by this event. */
  final ObjectNode json;

  private final boolean verified;

  AlertEvent(ObjectNode json, boolean verified) {
    this.json = json;
    this.verified = verified;
  }

  static AlertEvent of(ObjectNode json, boolean verified) {
    switch (type(json)) {
      case VerificationInReviewAlertEvent.TYPE:
        return new VerificationInReviewAlertEvent(json, verified);
      case BusinessVerificationInReviewAlertEvent.TYPE:
        return new BusinessVerificationInReviewAlertEvent(json, verified);
      case TransactionHeldAlertEvent.TYPE:
        return new TransactionHeldAlertEvent(json, verified);
      case AmlMonitoringHitAlertEvent.TYPE:
        return new AmlMonitoringHitAlertEvent(json, verified);
      case BillingLowBalanceAlertEvent.TYPE:
        return new BillingLowBalanceAlertEvent(json, verified);
      case BillingBankConnectionsEndingAlertEvent.TYPE:
        return new BillingBankConnectionsEndingAlertEvent(json, verified);
      case BillingAutorefillFailedAlertEvent.TYPE:
        return new BillingAutorefillFailedAlertEvent(json, verified);
      case BillingBackupCardChargedAlertEvent.TYPE:
        return new BillingBackupCardChargedAlertEvent(json, verified);
      case WebhookDeliveryFailingAlertEvent.TYPE:
        return new WebhookDeliveryFailingAlertEvent(json, verified);
      case ServiceDegradedAlertEvent.TYPE:
        return new ServiceDegradedAlertEvent(json, verified);
      case ServiceRecoveredAlertEvent.TYPE:
        return new ServiceRecoveredAlertEvent(json, verified);
      case TestAlertEvent.TYPE:
        return new TestAlertEvent(json, verified);
      default:
        return new UnknownAlertEvent(json, verified);
    }
  }

  /**
   * The alert type, for example {@code alert.verification.in_review}.
   *
   * @return the type; empty when the payload has no string {@code webhook_type}
   */
  public final String webhookType() {
    return type(json);
  }

  /** The alert discriminator: only a string {@code webhook_type}, never {@code event_type}. */
  private static String type(ObjectNode json) {
    JsonNode value = json.get("webhook_type");
    return value != null && value.isTextual() ? value.textValue() : "";
  }

  /**
   * {@code alert_id}: {@code alt_} and 16 hex characters, the same on every retry. Use it to drop
   * duplicate deliveries.
   *
   * @return the id
   */
  public final Optional<String> alertId() {
    return lenient(json, "alert_id", Conv.STRING);
  }

  /**
   * {@code created_at}: when Didit created the alert, in unix seconds. The same on every retry.
   *
   * @return the time
   */
  public final Optional<Long> createdAt() {
    return lenient(json, "created_at", Conv.LONG);
  }

  /**
   * {@code severity}: {@code info}, {@code warning} or {@code critical}.
   *
   * @return the severity
   */
  public final Optional<String> severity() {
    return lenient(json, "severity", Conv.STRING);
  }

  /**
   * {@code organization.id}: the organization the alert belongs to.
   *
   * @return the organization id
   */
  public final Optional<String> organizationId() {
    return lenient(object("organization"), "id", Conv.STRING);
  }

  /**
   * {@code organization.name}. May be empty.
   *
   * @return the organization name
   */
  public final Optional<String> organizationName() {
    return lenient(object("organization"), "name", Conv.STRING);
  }

  /**
   * {@code title}: a short English headline.
   *
   * @return the title
   */
  public final Optional<String> title() {
    return lenient(json, "title", Conv.STRING);
  }

  /**
   * {@code subtitle}: an English explanation. May be empty.
   *
   * @return the subtitle
   */
  public final Optional<String> subtitle() {
    return lenient(json, "subtitle", Conv.STRING);
  }

  /**
   * {@code url}: the related page in the Didit console.
   *
   * @return the link
   */
  public final Optional<String> url() {
    return lenient(json, "url", Conv.STRING);
  }

  /**
   * {@code data.event}: the event key, for example {@code session_in_review}.
   *
   * @return the event key
   */
  public final Optional<String> event() {
    return dataField("event", Conv.STRING);
  }

  /**
   * {@code data.label}: what the alert is about, for example {@code Session}.
   *
   * @return the label
   */
  public final Optional<String> label() {
    return dataField("label", Conv.STRING);
  }

  /**
   * {@code data.value}: the display value of {@link #label()}, for example {@code #1042}.
   *
   * @return the value
   */
  public final Optional<String> value() {
    return dataField("value", Conv.STRING);
  }

  /**
   * A copy of {@code data}, including keys this SDK version does not know.
   *
   * @return the data object; empty when the payload has none
   */
  public final ObjectNode data() {
    return object("data").deepCopy();
  }

  /**
   * Whether the delivery was verified with {@link Webhooks#verifyAlert}. False for {@link
   * Webhooks#parseAlert}.
   *
   * @return true when the signature was checked
   */
  public final boolean isVerified() {
    return verified;
  }

  /**
   * A copy of the whole payload.
   *
   * @return the JSON object
   */
  public final ObjectNode _json() {
    return json.deepCopy();
  }

  final <T> Optional<T> dataField(String field, Conv<T> conv) {
    return lenient(object("data"), field, conv);
  }

  private ObjectNode object(String field) {
    JsonNode value = json.get(field);
    return value != null && value.isObject() ? (ObjectNode) value : Json.nodes().objectNode();
  }

  static <T> Optional<T> lenient(JsonNode json, String field, Conv<T> conv) {
    JsonNode value = json.get(field);
    if (value == null || !hasType(value, conv)) {
      return Optional.empty();
    }
    try {
      return Optional.of(conv.read(value));
    } catch (UnexpectedResponseException e) {
      return Optional.empty();
    }
  }

  /** The shared converters coerce scalars; alert getters accept only the documented JSON type. */
  private static boolean hasType(JsonNode value, Conv<?> conv) {
    if (conv.equals(Conv.STRING)) {
      return value.isTextual();
    }
    if (conv.equals(Conv.DATE_TIME)) {
      // The shared converter also accepts a date alone as midnight.
      return value.isTextual() && value.asText().contains(":");
    }
    if (conv.equals(Conv.LONG)) {
      if (value.isFloat() || value.isDouble()) {
        return Double.isFinite(value.doubleValue());
      }
      return value.isNumber();
    }
    if (conv.equals(Conv.BOOLEAN)) {
      return value.isBoolean();
    }
    return !value.isNull();
  }

  @Override
  public String toString() {
    return getClass().getSimpleName()
        + "{type="
        + webhookType()
        + ", alertId="
        + alertId().orElse("none")
        + ", verified="
        + verified
        + "}";
  }
}
