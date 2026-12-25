package me.didit.webhooks;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.OffsetDateTime;
import java.util.Optional;
import me.didit.core.Conv;

/**
 * A service status alert: {@code alert.service.degraded} or {@code alert.service.recovered}. The
 * incident fields are under {@code data}; {@code service} and {@code incident_id} match {@code GET
 * /v3/status/}.
 */
public abstract class ServiceStatusAlertEvent extends AlertEvent {
  ServiceStatusAlertEvent(ObjectNode json, boolean verified) {
    super(json, verified);
  }

  /**
   * {@code data.service}: the service key, as in {@code GET /v3/status/}.
   *
   * @return the service key
   */
  public final Optional<String> service() {
    return dataField("service", Conv.STRING);
  }

  /**
   * {@code data.status}: {@code degraded} or {@code down} on {@code alert.service.degraded}, {@code
   * recovered} on {@code alert.service.recovered}.
   *
   * @return the status
   */
  public final Optional<String> status() {
    return dataField("status", Conv.STRING);
  }

  /**
   * {@code data.incident_id}: the incident {@code id} in {@code GET /v3/status/}.
   *
   * @return the incident id
   */
  public final Optional<String> incidentId() {
    return dataField("incident_id", Conv.STRING);
  }

  /**
   * {@code data.service_name}: the English service name.
   *
   * @return the name
   */
  public final Optional<String> serviceName() {
    return dataField("service_name", Conv.STRING);
  }

  /**
   * {@code data.state}: {@code degraded} or {@code down}; a resolved incident keeps its last state.
   *
   * @return the state
   */
  public final Optional<String> state() {
    return dataField("state", Conv.STRING);
  }

  /**
   * {@code data.affected}: the affected scope, such as a registry. May be empty.
   *
   * @return the scope
   */
  public final Optional<String> affected() {
    return dataField("affected", Conv.STRING);
  }

  /**
   * {@code data.country_name}: the affected country in English. May be empty.
   *
   * @return the country
   */
  public final Optional<String> countryName() {
    return dataField("country_name", Conv.STRING);
  }

  /**
   * {@code data.started_at}: when the incident started.
   *
   * @return the start time; empty when absent or not an ISO 8601 date-time string
   */
  public final Optional<OffsetDateTime> startedAt() {
    return incidentTime("started_at");
  }

  /**
   * {@code data.resolved_at}: when the incident ended; empty while it is open.
   *
   * @return the end time; empty while open, or when not an ISO 8601 date-time string
   */
  public final Optional<OffsetDateTime> resolvedAt() {
    return incidentTime("resolved_at");
  }

  private Optional<OffsetDateTime> incidentTime(String key) {
    // The shared converter also accepts dates at midnight. Incident fields require a time.
    return dataField(key, Conv.STRING)
        .map(String::trim)
        .filter(text -> text.indexOf('T') >= 0 || text.indexOf('t') >= 0 || text.indexOf(' ') >= 0)
        .flatMap(text -> dataField(key, Conv.DATE_TIME));
  }

  /**
   * {@code data.duration_minutes}: whole minutes from start to recovery; empty while it is open.
   *
   * @return the duration
   */
  public final Optional<Long> durationMinutes() {
    return dataField("duration_minutes", Conv.LONG);
  }

  /**
   * {@code data.title}: the English incident headline (not the alert's {@link #title()}).
   *
   * @return the incident headline
   */
  public final Optional<String> incidentTitle() {
    return dataField("title", Conv.STRING);
  }

  /**
   * {@code data.body}: the English incident description.
   *
   * @return the description
   */
  public final Optional<String> incidentBody() {
    return dataField("body", Conv.STRING);
  }
}
