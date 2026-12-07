package me.didit.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;

/** One HTTP response as returned by an {@link HttpTransport}. Close it to release the body. */
public final class TransportResponse implements AutoCloseable {
  private static final byte[] EMPTY = new byte[0];

  private final int statusCode;
  private final Headers headers;
  private final byte @Nullable [] rawBytes;
  private @Nullable InputStream body;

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
    this.rawBytes = null;
    this.body = body;
  }

  /**
   * Creates a response with an in-memory body.
   *
   * @param statusCode the HTTP status
   * @param headers the response headers
   * @param body the response body
   */
  public TransportResponse(int statusCode, Headers headers, byte[] body) {
    this.statusCode = statusCode;
    this.headers = headers;
    this.rawBytes = body.length == 0 ? EMPTY : body.clone();
    this.body = null;
  }

  private TransportResponse(int statusCode, Headers headers, byte[] ownedBytes, boolean owned) {
    this.statusCode = statusCode;
    this.headers = headers;
    this.rawBytes = ownedBytes;
    this.body = null;
  }

  /** Package-private zero-copy factory for transports that own the freshly buffered byte array. */
  static TransportResponse ofBytes(int statusCode, Headers headers, byte[] ownedBytes) {
    return new TransportResponse(statusCode, headers, ownedBytes, true);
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
    InputStream in = body;
    if (in == null) {
      in = new ByteArrayInputStream(rawBytes != null ? rawBytes : EMPTY);
      body = in;
    }
    return in;
  }

  byte[] readBody() throws IOException {
    if (rawBytes != null && body == null) {
      return rawBytes;
    }
    try (InputStream in = body()) {
      return in.readAllBytes();
    }
  }

  @Override
  public void close() {
    InputStream in = body;
    if (in == null) {
      return;
    }
    try {
      in.close();
    } catch (IOException e) {
      // Nothing useful to do: the response is being discarded.
    }
  }
}
