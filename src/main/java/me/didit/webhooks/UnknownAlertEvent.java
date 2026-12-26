package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * An alert type this SDK version does not know. The envelope getters still work, and the payload is
 * kept: read it with {@link #payload()}. Ignore it or log it; do not reject the delivery.
 */
public final class UnknownAlertEvent extends AlertEvent {
  UnknownAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }

  /**
   * The whole payload.
   *
   * @return a copy of the JSON object
   */
  public ObjectNode payload() {
    return _json();
  }
}
