package me.didit.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;

/** A 2xx response handed to a {@link ResponseHandler}. */
public final class SuccessResponse {
  final ApiClient client;
  final ApiRequest request;
  final RequestOptions options;
  final URI uri;
  private final TransportResponse response;
  private final byte[] body;
  private final boolean sanitizeStream;

  SuccessResponse(
      ApiClient client,
      ApiRequest request,
      RequestOptions options,
      URI uri,
      TransportResponse response,
      boolean streaming,
      boolean sanitizeStream)
      throws IOException {
    this.client = client;
    this.request = request;
    this.options = options;
    this.uri = uri;
    this.response = response;
    this.sanitizeStream = sanitizeStream;
    this.body = streaming ? new byte[0] : response.readBody();
  }

  /**
   * The HTTP status.
   *
   * @return the status
   */
  public int statusCode() {
    return response.statusCode();
  }

  /**
   * The response headers.
   *
   * @return the headers
   */
  public Headers headers() {
    return response.headers();
  }

  /**
   * The body parsed as JSON.
   *
   * @return the JSON value; JSON null for an empty body
   * @throws me.didit.errors.UnexpectedResponseException when the body is not JSON
   */
  public JsonNode json() {
    if (body.length == 0) {
      return Json.nodes().nullNode();
    }
    String contentType = headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
    if (!contentType.isEmpty() && !contentType.contains("json")) {
      throw new me.didit.errors.UnexpectedResponseException(
          request.describe() + " returned a non-JSON Content-Type instead of JSON");
    }
    return Json.parse(body);
  }

  InputStream stream() {
    InputStream raw = response.body();
    return sanitizeStream ? new SanitizingInputStream(raw) : raw;
  }

  /**
   * Wraps a streamed transport body on credential-bearing calls so read and close failures never
   * expose raw transport messages or causes, without buffering the response.
   */
  static final class SanitizingInputStream extends InputStream {
    private final InputStream delegate;

    SanitizingInputStream(InputStream delegate) {
      this.delegate = delegate;
    }

    private static IOException sanitizedIo() {
      return new IOException("transport failure (details withheld)");
    }

    @Override
    public int read() throws IOException {
      try {
        return delegate.read();
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public int read(byte[] b) throws IOException {
      return read(b, 0, b.length);
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
      Objects.checkFromIndexSize(off, len, b.length);
      if (len == 0) {
        return 0;
      }
      try {
        return delegate.read(b, off, len);
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public byte[] readAllBytes() throws IOException {
      try {
        return delegate.readAllBytes();
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public byte[] readNBytes(int len) throws IOException {
      if (len < 0) {
        throw new IllegalArgumentException("len < 0");
      }
      try {
        return delegate.readNBytes(len);
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public int readNBytes(byte[] b, int off, int len) throws IOException {
      Objects.checkFromIndexSize(off, len, b.length);
      try {
        return delegate.readNBytes(b, off, len);
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public long skip(long n) throws IOException {
      try {
        return delegate.skip(n);
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public int available() throws IOException {
      try {
        return delegate.available();
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public void close() throws IOException {
      try {
        delegate.close();
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public void mark(int readlimit) {
      try {
        delegate.mark(readlimit);
      } catch (RuntimeException e) {
        throw new UncheckedIOException(sanitizedIo());
      }
    }

    @Override
    public void reset() throws IOException {
      try {
        delegate.reset();
      } catch (IOException | RuntimeException e) {
        throw sanitizedIo();
      }
    }

    @Override
    public boolean markSupported() {
      try {
        return delegate.markSupported();
      } catch (RuntimeException e) {
        throw new UncheckedIOException(sanitizedIo());
      }
    }
  }
}
