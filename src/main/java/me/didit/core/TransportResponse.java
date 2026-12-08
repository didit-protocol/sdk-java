package me.didit.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;

/** One HTTP response as returned by an {@link HttpTransport}. Close it to release the body. */
public final class TransportResponse implements AutoCloseable {
  private final int statusCode;
  private final Headers headers;
  private @Nullable InputStream body;
  private final byte @Nullable [] bufferedBody;

  /**
   * Creates a response.
   *
   * @param statusCode the HTTP status
   * @param headers the response headers
   * @param body the response body; closed by {@link #close()}
   */
  public TransportResponse(int statusCode, Headers headers, InputStream body) {
    this.statusCode = statusCode;
    this.headers = headers;
    this.body = body;
    this.bufferedBody = null;
  }

  /**
   * Creates a response with an in-memory body.
   *
   * @param statusCode the HTTP status
   * @param headers the response headers
   * @param body the response body
   */
  public TransportResponse(int statusCode, Headers headers, byte[] body) {
    this(statusCode, headers, body.length == 0 ? body : body.clone(), true);
  }

  TransportResponse(int statusCode, Headers headers, byte[] body, boolean owned) {
    this.statusCode = statusCode;
    this.headers = headers;
    this.body = null;
    this.bufferedBody = owned ? body : body.clone();
  }

  /**
   * The HTTP status.
   *
   * @return the status
   */
  public int statusCode() {
    return statusCode;
  }

  /**
   * The response headers.
   *
   * @return the headers
   */
  public Headers headers() {
    return headers;
  }

  /**
   * The response body.
   *
   * @return the body stream
   */
  public InputStream body() {
    InputStream current = body;
    if (current != null) {
      return current;
    }
    byte[] bytes = bufferedBody;
    InputStream created = new ByteArrayInputStream(bytes == null ? new byte[0] : bytes);
    body = created;
    return created;
  }

  byte[] readBody() throws IOException {
    if (bufferedBody != null && body == null) {
      return bufferedBody;
    }
    try (InputStream in = body()) {
      return in.readAllBytes();
    }
  }

  @Override
  public void close() {
    InputStream current = body;
    if (current == null) {
      return;
    }
    try {
      current.close();
    } catch (IOException e) {
      // Nothing useful to do: the response is being discarded.
    }
  }
}
