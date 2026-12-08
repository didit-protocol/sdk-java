package me.didit.webhooks;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
<<<<<<< HEAD
import java.util.function.Supplier;
import java.util.regex.Pattern;
=======
>>>>>>> origin/main
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import me.didit.core.Json;
import me.didit.errors.ConfigurationException;
import me.didit.errors.WebhookVerificationException;
import me.didit.errors.WebhookVerificationException.Reason;
import org.jspecify.annotations.Nullable;

/**
 * Verifies Didit webhook deliveries and parses them into typed events (DESIGN 9). No framework
 * dependency: pass the raw body and the request headers.
 *
 * <pre>{@code
 * WebhookEvent event = Webhooks.verify(rawBody, headers, System.getenv("DIDIT_WEBHOOK_SECRET"));
 * if (event instanceof SessionStatusUpdatedEvent) {
 *   SessionStatusUpdatedEvent e = (SessionStatusUpdatedEvent) event;
 *   System.out.println(e.sessionId() + " is " + e.status());
 * }
 * }</pre>
 *
 * <p>Verify the raw body whenever your framework gives access to it. {@code X-Signature-V2} also
 * survives middleware that re-encodes JSON, and {@link #verifyParsed} checks only that one.
 */
public final class Webhooks {
  /** The signature headers, current secret first. */
  static final String SIGNATURE = "X-Signature";

  static final String SIGNATURE_PREVIOUS = "X-Signature-Previous";
  static final String SIGNATURE_V2 = "X-Signature-V2";
  static final String SIGNATURE_V2_PREVIOUS = "X-Signature-V2-Previous";
  static final String SIGNATURE_SIMPLE = "X-Signature-Simple";
  static final String SIGNATURE_SIMPLE_PREVIOUS = "X-Signature-Simple-Previous";
  static final String TIMESTAMP = "X-Timestamp";

<<<<<<< HEAD
  private static final List<String> ALL_SIGNATURES =
      List.of(
          SIGNATURE,
          SIGNATURE_PREVIOUS,
          SIGNATURE_V2,
          SIGNATURE_V2_PREVIOUS,
          SIGNATURE_SIMPLE,
          SIGNATURE_SIMPLE_PREVIOUS);
  private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");
  private static final Pattern DIGITS = Pattern.compile("[0-9]{1,20}");
  private static final Pattern ALERT_DIGITS = Pattern.compile("[0-9]+");
=======
  private static final char[] HEX_LOWER = "0123456789abcdef".toCharArray();

  private static final ThreadLocal<CachedMac> HMAC_SHA256 = ThreadLocal.withInitial(CachedMac::new);

  private static final class CachedMac {
    final Mac mac;
    @Nullable String secret;

    CachedMac() {
      try {
        this.mac = Mac.getInstance("HmacSHA256");
      } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("HmacSHA256 is not available", e);
      }
    }

    byte[] compute(String key, byte[] message) {
      if (!key.equals(secret)) {
        try {
          mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
          secret = key;
        } catch (InvalidKeyException e) {
          secret = null;
          throw new IllegalStateException("HmacSHA256 key initialization failed", e);
        }
      }
      return mac.doFinal(message);
    }
  }
>>>>>>> origin/main

  private static final ObjectMapper STRICT =
      JsonMapper.builder()
          .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .configure(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES, false)
          .disable(JsonReadFeature.ALLOW_NON_NUMERIC_NUMBERS)
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .build();

  static {
    STRICT
        .getFactory()
        .setStreamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(500).build());
  }

  private Webhooks() {}

  /**
   * Verifies a delivery with one secret and the default options.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the endpoint's webhook secret
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static WebhookEvent verify(String rawBody, Map<String, ?> headers, String secret) {
    return verify(
        rawBody.getBytes(StandardCharsets.UTF_8),
        WebhookHeaders.fromMap(headers),
        VerifyOptions.of(secret));
  }

  /**
   * Verifies a delivery with one secret and the default options.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the endpoint's webhook secret
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static WebhookEvent verify(byte[] rawBody, Map<String, ?> headers, String secret) {
    return verify(rawBody, WebhookHeaders.fromMap(headers), VerifyOptions.of(secret));
  }

  /**
   * Verifies a delivery.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param options the secrets, tolerance and Simple opt-in
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static WebhookEvent verify(String rawBody, Map<String, ?> headers, VerifyOptions options) {
    return verify(
        rawBody.getBytes(StandardCharsets.UTF_8), WebhookHeaders.fromMap(headers), options);
  }

  /**
   * Verifies a delivery.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param options the secrets, tolerance and Simple opt-in
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static WebhookEvent verify(byte[] rawBody, Map<String, ?> headers, VerifyOptions options) {
    return verify(rawBody, WebhookHeaders.fromMap(headers), options);
  }

  /**
   * Verifies a delivery with one secret, reading headers through a function such as {@code
   * request::getHeader} (Servlet) or {@code headers::getFirst} (Spring).
   *
   * @param rawBody the request body exactly as received
   * @param headers returns a header's value by name, or {@code null}
   * @param secret the endpoint's webhook secret
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static WebhookEvent verify(
      byte[] rawBody, Function<String, @Nullable String> headers, String secret) {
    return verify(rawBody, headers, VerifyOptions.of(secret));
  }

  /**
   * Verifies a delivery, reading headers through a function such as {@code request::getHeader}.
   *
   * @param rawBody the request body exactly as received
   * @param headers returns a header's value by name, or {@code null}
   * @param options the secrets, tolerance and Simple opt-in
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static WebhookEvent verify(
      byte[] rawBody, Function<String, @Nullable String> headers, VerifyOptions options) {
    return verify(rawBody, WebhookHeaders.fromLookup(headers), options);
  }

  private static WebhookEvent verify(
      byte[] rawBody, WebhookHeaders headers, VerifyOptions options) {
    List<String> secrets = secrets(options);
    ObjectNode payload = parse(rawBody);
    checkTimestamp(payload, headers.timestamp, options);
    requireAnySignature(headers);
    byte[] sig = decodeHex64(headers.sig);
    byte[] sigPrev = decodeHex64(headers.sigPrev);
    if (sig != null || sigPrev != null) {
      for (String secret : secrets) {
        byte[] expected = hmacBytes(secret, rawBody);
        if ((sig != null && MessageDigest.isEqual(expected, sig))
            || (sigPrev != null && MessageDigest.isEqual(expected, sigPrev))) {
          return WebhookEvent.of(payload, VerifiedBy.SIGNATURE);
        }
      }
    }
    return verifyCanonicalOrSimple(payload, headers, secrets, options.allowSimple());
  }

  /**
   * Verifies a delivery whose body the framework already parsed. Only {@code X-Signature-V2} can be
   * checked this way; prefer {@link #verify} with the raw body.
   *
   * @param payload the parsed JSON body
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the endpoint's webhook secret
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static WebhookEvent verifyParsed(JsonNode payload, Map<String, ?> headers, String secret) {
    return verifyParsed(payload, WebhookHeaders.fromMap(headers), VerifyOptions.of(secret));
  }

  /**
   * Verifies a delivery whose body the framework parsed into a map (for example Spring's
   * {@code @RequestBody Map<String, Object>}). Only {@code X-Signature-V2} can be checked this way.
   *
   * @param payload the parsed JSON body
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the endpoint's webhook secret
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static WebhookEvent verifyParsed(
      Map<String, ?> payload, Map<String, ?> headers, String secret) {
    return verifyParsed(
        Json.toNode(payload), WebhookHeaders.fromMap(headers), VerifyOptions.of(secret));
  }

  /**
   * Verifies a delivery whose body the framework already parsed. Only {@code X-Signature-V2} can be
   * checked this way; {@link VerifyOptions.Builder#allowSimple} applies to {@link #verify} only.
   *
   * @param payload the parsed JSON body
   * @param headers the request headers; values may be strings or lists of strings
   * @param options the secrets and tolerance
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static WebhookEvent verifyParsed(
      JsonNode payload, Map<String, ?> headers, VerifyOptions options) {
    return verifyParsed(payload, WebhookHeaders.fromMap(headers), options);
  }

  /**
   * Verifies a delivery whose body the framework already parsed, reading headers through a
   * function. Only {@code X-Signature-V2} can be checked this way; {@link
   * VerifyOptions.Builder#allowSimple} applies to {@link #verify} only.
   *
   * @param payload the parsed JSON body
   * @param headers returns a header's value by name, or {@code null}
   * @param options the secrets and tolerance
   * @return the typed event
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static WebhookEvent verifyParsed(
      JsonNode payload, Function<String, @Nullable String> headers, VerifyOptions options) {
    return verifyParsed(payload, WebhookHeaders.fromLookup(headers), options);
  }

  private static WebhookEvent verifyParsed(
      JsonNode payload, WebhookHeaders headers, VerifyOptions options) {
    List<String> secrets = secrets(options);
    if (!payload.isObject()) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, "The body is not a JSON object");
    }
    ObjectNode object = ((ObjectNode) payload).deepCopy();
    checkTimestamp(object, headers.timestamp, options);
    requireAnySignature(headers);
    return verifyCanonicalOrSimple(object, headers, secrets, false);
  }

  /**
   * The canonical JSON of a body: what {@code X-Signature-V2} signs (DESIGN 9.2).
   *
   * @param rawBody the request body
   * @return the canonical JSON
   * @throws WebhookVerificationException with {@code invalid_payload} when the body is not JSON
   *     Didit could have sent
   */
  public static String canonicalJson(String rawBody) {
    return canonical(parse(rawBody.getBytes(StandardCharsets.UTF_8)));
  }

  /**
   * The canonical JSON of a parsed body.
   *
   * @param payload the parsed body
   * @return the canonical JSON
   * @throws WebhookVerificationException with {@code invalid_payload} for NaN, infinite numbers or
   *     lone surrogates
   */
  public static String canonicalJson(JsonNode payload) {
    return canonical(payload);
  }

  /**
   * Parses a payload into a typed event without verifying it, for payloads that were verified
   * elsewhere or for tests. {@link WebhookEvent#verifiedBy()} is {@link VerifiedBy#NONE}.
   *
   * @param payload the JSON body
   * @return the typed event
   * @throws WebhookVerificationException with {@code invalid_payload} when it is not an object
   */
  public static WebhookEvent parseEvent(JsonNode payload) {
    if (!payload.isObject()) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, "The body is not a JSON object");
    }
    return WebhookEvent.of(((ObjectNode) payload).deepCopy(), VerifiedBy.NONE);
  }

  // -- alert webhooks (DESIGN 9.5) ----------------------------------------------

  /**
   * Verifies an alert webhook delivery with one secret and the five-minute tolerance. Alerts are
   * signed differently from verification webhooks: {@code X-Signature-V2} is the HMAC of {@code
   * X-Timestamp + "." + raw body}, keyed with the full {@code whsec_} secret.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the destination's full signing secret, including {@code whsec_}
   * @return the typed alert
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh; answer
   *     with 400, since 401 marks the destination for reconnection
   * @throws ConfigurationException when the secret is empty
   */
  public static AlertEvent verifyAlert(byte[] rawBody, Map<String, ?> headers, String secret) {
    return verifyAlert(rawBody, lookup(headers), VerifyOptions.of(secret));
  }

  /**
   * Verifies an alert webhook delivery with one secret and the five-minute tolerance. The string is
   * encoded as UTF-8; prefer the {@code byte[]} overload when the framework gives raw bytes.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param secret the destination's full signing secret, including {@code whsec_}
   * @return the typed alert
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when the secret is empty
   */
  public static AlertEvent verifyAlert(String rawBody, Map<String, ?> headers, String secret) {
    // The string is encoded only after both headers passed, and that encoding is already a private
    // copy, so it is not copied again.
    return verifyAlert(
        () -> rawBody.getBytes(StandardCharsets.UTF_8), lookup(headers), VerifyOptions.of(secret));
  }

  /**
   * Verifies an alert webhook delivery. Each secret in {@code options} is tried; {@link
   * VerifyOptions.Builder#allowSimple} does not apply, because alerts carry no Simple signature.
   *
   * @param rawBody the request body exactly as received
   * @param headers the request headers; values may be strings or lists of strings
   * @param options the secrets and tolerance
   * @return the typed alert
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static AlertEvent verifyAlert(
      byte[] rawBody, Map<String, ?> headers, VerifyOptions options) {
    return verifyAlert(rawBody, lookup(headers), options);
  }

  /**
   * Verifies an alert webhook delivery, reading headers through a function such as {@code
   * request::getHeader}.
   *
   * <p>In order: the secret must not be empty; {@code X-Timestamp}, as received and untrimmed, must
   * be ASCII digits ({@code missing_timestamp}), at most 20 of them ({@code
   * timestamp_out_of_tolerance} beyond that), within the tolerance of now ({@code
   * timestamp_out_of_tolerance}); {@code X-Signature-V2} must be present and not empty ({@code
   * missing_signature}), 64 lowercase hex characters as received, and match in constant time
   * ({@code invalid_signature}). Only then is the body parsed: not a JSON object, or no string
   * {@code webhook_type}, is {@code invalid_payload}. It is parsed from the same private copy of
   * {@code rawBody} that was signed, and that copy is made only after both headers passed.
   *
   * @param rawBody the request body exactly as received
   * @param headers returns a header's value by name, or {@code null}
   * @param options the secrets and tolerance
   * @return the typed alert
   * @throws WebhookVerificationException when the delivery is not authentic or not fresh
   * @throws ConfigurationException when no secret or an empty one is given
   */
  public static AlertEvent verifyAlert(
      byte[] rawBody, Function<String, @Nullable String> headers, VerifyOptions options) {
    Objects.requireNonNull(rawBody, "rawBody");
    return verifyAlert(rawBody::clone, headers, options);
  }

  /**
   * The alert checks. {@code rawBody} is called once, only after both headers are well formed and
   * the timestamp is fresh, and must return a private copy of the body bytes.
   */
  static AlertEvent verifyAlert(
      Supplier<byte[]> rawBody, Function<String, @Nullable String> headers, VerifyOptions options) {
    List<String> secrets = secrets(options);
    // Both headers are checked exactly as received: no trimming, and nothing is copied or hashed
    // before they are well formed.
    String timestamp = headers.apply(TIMESTAMP);
    if (timestamp == null || !ALERT_DIGITS.matcher(timestamp).matches()) {
      throw new WebhookVerificationException(
          Reason.MISSING_TIMESTAMP, "The alert has no X-Timestamp of ASCII digits");
    }
    if (timestamp.length() > 20) {
      throw new WebhookVerificationException(
          Reason.TIMESTAMP_OUT_OF_TOLERANCE, "The alert timestamp is out of range");
    }
    BigInteger now = BigInteger.valueOf(options.clock().instant().getEpochSecond());
    BigInteger tolerance = BigInteger.valueOf(options.tolerance().toSeconds());
    if (now.subtract(new BigInteger(timestamp)).abs().compareTo(tolerance) > 0) {
      throw new WebhookVerificationException(
          Reason.TIMESTAMP_OUT_OF_TOLERANCE,
          "The alert timestamp is more than " + tolerance + " seconds from now");
    }
    String signature = headers.apply(SIGNATURE_V2);
    if (signature == null || signature.isEmpty()) {
      throw new WebhookVerificationException(
          Reason.MISSING_SIGNATURE, "The alert has no X-Signature-V2 header");
    }
    if (!HEX64.matcher(signature).matches()) {
      throw new WebhookVerificationException(
          Reason.INVALID_SIGNATURE, "X-Signature-V2 is not 64 lowercase hex characters");
    }
    // One private snapshot of the body: the same bytes are signed and parsed, even if the caller
    // reuses its buffer meanwhile.
    byte[] body = rawBody.get();
    byte[] prefix = (timestamp + ".").getBytes(StandardCharsets.US_ASCII);
    byte[] provided = signature.getBytes(StandardCharsets.US_ASCII);
    boolean matched = false;
    for (String secret : secrets) {
      byte[] expected = hmac(secret, prefix, body).getBytes(StandardCharsets.US_ASCII);
      matched |= MessageDigest.isEqual(expected, provided);
    }
    if (!matched) {
      throw new WebhookVerificationException(
          Reason.INVALID_SIGNATURE, "X-Signature-V2 does not match the alert secret");
    }
    ObjectNode payload = parse(body);
    JsonNode webhookType = payload.get("webhook_type");
    if (webhookType == null || !webhookType.isTextual()) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, "The alert has no string webhook_type");
    }
    return AlertEvent.of(payload, true);
  }

  /**
   * Parses an alert payload into a typed alert without verifying it, for payloads verified
   * elsewhere or for tests. {@link AlertEvent#isVerified()} is false.
   *
   * @param payload the JSON body
   * @return the typed alert
   * @throws WebhookVerificationException with {@code invalid_payload} when it is not an object
   */
  public static AlertEvent parseAlert(JsonNode payload) {
    if (!payload.isObject()) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, "The body is not a JSON object");
    }
    return AlertEvent.of(((ObjectNode) payload).deepCopy(), false);
  }

  // -- steps -------------------------------------------------------------------

  private static WebhookEvent verifyCanonicalOrSimple(
      ObjectNode payload, WebhookHeaders headers, List<String> secrets, boolean allowSimple) {
    byte[] sigV2 = decodeHex64(headers.sigV2);
    byte[] sigV2Prev = decodeHex64(headers.sigV2Prev);
    if (sigV2 != null || sigV2Prev != null) {
      byte[] canonical = canonical(payload).getBytes(StandardCharsets.UTF_8);
      for (String secret : secrets) {
        byte[] expected = hmacBytes(secret, canonical);
        if ((sigV2 != null && MessageDigest.isEqual(expected, sigV2))
            || (sigV2Prev != null && MessageDigest.isEqual(expected, sigV2Prev))) {
          return WebhookEvent.of(payload, VerifiedBy.SIGNATURE_V2);
        }
      }
    }
    if (allowSimple) {
      byte[] sigSimple = decodeHex64(headers.sigSimple);
      byte[] sigSimplePrev = decodeHex64(headers.sigSimplePrev);
      if (sigSimple != null || sigSimplePrev != null) {
        byte[] simple = simpleString(payload).getBytes(StandardCharsets.UTF_8);
        for (String secret : secrets) {
          byte[] expected = hmacBytes(secret, simple);
          if ((sigSimple != null && MessageDigest.isEqual(expected, sigSimple))
              || (sigSimplePrev != null && MessageDigest.isEqual(expected, sigSimplePrev))) {
            return WebhookEvent.of(payload, VerifiedBy.SIGNATURE_SIMPLE);
          }
        }
      }
    }
    throw new WebhookVerificationException(
        Reason.INVALID_SIGNATURE, "No webhook signature matched the secret");
  }

  private static List<String> secrets(VerifyOptions options) {
    List<String> secrets = options.secrets();
    if (secrets.isEmpty()) {
      throw new ConfigurationException("A webhook secret is required");
    }
    for (String secret : secrets) {
      if (secret.trim().isEmpty()) {
        throw new ConfigurationException("A webhook secret must not be empty");
      }
    }
    return secrets;
  }

  static ObjectNode parse(byte[] rawBody) {
<<<<<<< HEAD
    String text;
    try {
      text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(rawBody))
              .toString();
    } catch (CharacterCodingException e) {
=======
    if (!isValidUtf8(rawBody)) {
>>>>>>> origin/main
      throw new WebhookVerificationException(Reason.INVALID_PAYLOAD, "The body is not UTF-8");
    }
    if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
      text = text.substring(1);
    }
    JsonNode node;
    try (JsonParser parser = STRICT.createParser(text)) {
      node = STRICT.readTree(parser);
      if (parser.nextToken() != null) {
        throw new WebhookVerificationException(Reason.INVALID_PAYLOAD, "Trailing data after JSON");
      }
    } catch (IOException e) {
      throw new WebhookVerificationException(Reason.INVALID_PAYLOAD, "The body is not valid JSON");
    }
    if (node == null || !node.isObject()) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, "The body is not a JSON object");
    }
    return (ObjectNode) node;
  }

  /** Zero-allocation RFC 3629 UTF-8 validator (rejects overlongs, surrogates, and > U+10FFFF). */
  static boolean isValidUtf8(byte[] bytes) {
    int i = 0;
    int len = bytes.length;
    while (i < len) {
      int b0 = bytes[i] & 0xff;
      if (b0 < 0x80) {
        i++;
      } else if (b0 >= 0xC2 && b0 <= 0xDF) {
        if (i + 1 >= len || (bytes[i + 1] & 0xC0) != 0x80) {
          return false;
        }
        i += 2;
      } else if (b0 >= 0xE0 && b0 <= 0xEF) {
        if (i + 2 >= len) {
          return false;
        }
        int b1 = bytes[i + 1] & 0xff;
        int b2 = bytes[i + 2] & 0xff;
        if ((b2 & 0xC0) != 0x80) {
          return false;
        }
        if (b0 == 0xE0) {
          if (b1 < 0xA0 || b1 > 0xBF) {
            return false;
          }
        } else if (b0 == 0xED) {
          if (b1 < 0x80 || b1 > 0x9F) {
            return false;
          }
        } else if ((b1 & 0xC0) != 0x80) {
          return false;
        }
        i += 3;
      } else if (b0 >= 0xF0 && b0 <= 0xF4) {
        if (i + 3 >= len) {
          return false;
        }
        int b1 = bytes[i + 1] & 0xff;
        int b2 = bytes[i + 2] & 0xff;
        int b3 = bytes[i + 3] & 0xff;
        if ((b2 & 0xC0) != 0x80 || (b3 & 0xC0) != 0x80) {
          return false;
        }
        if (b0 == 0xF0) {
          if (b1 < 0x90 || b1 > 0xBF) {
            return false;
          }
        } else if (b0 == 0xF4) {
          if (b1 < 0x80 || b1 > 0x8F) {
            return false;
          }
        } else if ((b1 & 0xC0) != 0x80) {
          return false;
        }
        i += 4;
      } else {
        return false;
      }
    }
    return true;
  }

  private static void checkTimestamp(
      ObjectNode payload, @Nullable String header, VerifyOptions options) {
    JsonNode value = payload.get("timestamp");
    if (value == null || !value.isIntegralNumber()) {
      throw new WebhookVerificationException(
          Reason.MISSING_TIMESTAMP, "The body has no integer timestamp");
    }
    long nowSec = options.clock().instant().getEpochSecond();
    long tolSec = options.tolerance().toSeconds();
    if (value.canConvertToLong()) {
      long ts = value.longValue();
      if (header != null) {
        if (!isDigits1To20(header) || !matchesLongDecimal(header, ts)) {
          throw new WebhookVerificationException(
              Reason.TIMESTAMP_MISMATCH, "X-Timestamp differs from the body's timestamp");
        }
      }
      if (exceedsTolerance(nowSec, ts, tolSec)) {
        throw new WebhookVerificationException(
            Reason.TIMESTAMP_OUT_OF_TOLERANCE,
            "The delivery timestamp is more than " + tolSec + " seconds from now");
      }
      return;
    }
    BigInteger timestamp = value.bigIntegerValue();
    if (header != null) {
      if (!isDigits1To20(header) || !new BigInteger(header).equals(timestamp)) {
        throw new WebhookVerificationException(
            Reason.TIMESTAMP_MISMATCH, "X-Timestamp differs from the body's timestamp");
      }
    }
    BigInteger now = BigInteger.valueOf(nowSec);
    BigInteger tolerance = BigInteger.valueOf(tolSec);
    if (now.subtract(timestamp).abs().compareTo(tolerance) > 0) {
      throw new WebhookVerificationException(
          Reason.TIMESTAMP_OUT_OF_TOLERANCE,
          "The delivery timestamp is more than " + tolerance + " seconds from now");
    }
  }

  private static boolean matchesLongDecimal(String digits, long expected) {
    if (expected < 0) {
      return false;
    }
    // Strip leading zeros if any (BigInteger("00123") == 123).
    int start = 0;
    while (start < digits.length() - 1 && digits.charAt(start) == '0') {
      start++;
    }
    int len = digits.length() - start;
    if (len > 19) {
      return false;
    }
    try {
      return Long.parseLong(digits, start, digits.length(), 10) == expected;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static boolean exceedsTolerance(long now, long ts, long tolerance) {
    if (now >= ts) {
      long diff = now - ts;
      return diff < 0 || diff > tolerance;
    }
    long diff = ts - now;
    return diff < 0 || diff > tolerance;
  }

  private static boolean isDigits1To20(String value) {
    int len = value.length();
    if (len == 0 || len > 20) {
      return false;
    }
    for (int i = 0; i < len; i++) {
      char c = value.charAt(i);
      if (c < '0' || c > '9') {
        return false;
      }
    }
    return true;
  }

  private static void requireAnySignature(WebhookHeaders headers) {
    if (!headers.hasAnySignature()) {
      throw new WebhookVerificationException(
          Reason.MISSING_SIGNATURE, "The delivery has no signature header");
    }
  }

  private static String canonical(JsonNode payload) {
    try {
      return CanonicalJson.write(payload);
    } catch (CanonicalJson.InvalidValueException e) {
      throw new WebhookVerificationException(
          Reason.INVALID_PAYLOAD, String.valueOf(e.getMessage()));
    }
  }

  /** {@code "{timestamp}:{session_id}:{status}:{webhook_type}"} with Python's {@code str()}. */
  static String simpleString(ObjectNode payload) {
    return pythonStr(payload.get("timestamp"))
        + ":"
        + pythonStr(payload.get("session_id"))
        + ":"
        + pythonStr(payload.get("status"))
        + ":"
        + pythonStr(payload.get("webhook_type"));
  }

  static String pythonStr(@Nullable JsonNode value) {
    if (value == null) {
      return "";
    }
    if (value.isTextual()) {
      return value.textValue();
    }
    return pythonRepr(value);
  }

  private static String pythonRepr(JsonNode value) {
    if (value.isNull()) {
      return "None";
    }
    if (value.isBoolean()) {
      return value.booleanValue() ? "True" : "False";
    }
    if (value.isIntegralNumber()) {
      return value.bigIntegerValue().toString();
    }
    if (value.isNumber()) {
      BigDecimal decimal = value.decimalValue();
      return CanonicalJson.pythonRepr(Double.parseDouble(decimal.toString()));
    }
    if (value.isTextual()) {
      String text = value.textValue();
      String quote = text.contains("'") && !text.contains("\"") ? "\"" : "'";
      return quote + text.replace("\\", "\\\\").replace(quote, "\\" + quote) + quote;
    }
    StringBuilder out = new StringBuilder();
    if (value.isArray()) {
      out.append('[');
      boolean first = true;
      for (JsonNode item : value) {
        out.append(first ? "" : ", ").append(pythonRepr(item));
        first = false;
      }
      return out.append(']').toString();
    }
    out.append('{');
    boolean first = true;
    for (Map.Entry<String, JsonNode> entry : value.properties()) {
      out.append(first ? "" : ", ");
      out.append(pythonRepr(Json.nodes().textNode(entry.getKey())));
      out.append(": ").append(pythonRepr(entry.getValue()));
      first = false;
    }
    return out.append('}').toString();
  }

  static byte[] hmacBytes(String secret, byte[] message) {
    return HMAC_SHA256.get().compute(secret, message);
  }

  static String hmac(String secret, byte[] message) {
<<<<<<< HEAD
    return hmac(secret, new byte[0], message);
  }

  /** The lowercase hex HMAC-SHA256 of {@code prefix} followed by {@code message}. */
  static String hmac(String secret, byte[] prefix, byte[] message) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      mac.update(prefix);
      byte[] digest = mac.doFinal(message);
      StringBuilder hex = new StringBuilder(64);
      for (byte b : digest) {
        hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
=======
    byte[] digest = hmacBytes(secret, message);
    char[] hex = new char[64];
    for (int i = 0; i < 32; i++) {
      int v = digest[i] & 0xff;
      hex[i * 2] = HEX_LOWER[v >>> 4];
      hex[i * 2 + 1] = HEX_LOWER[v & 0x0f];
    }
    return new String(hex);
  }

  static byte @Nullable [] decodeHex64(@Nullable String provided) {
    if (provided == null || provided.length() != 64) {
      return null;
    }
    byte[] out = new byte[32];
    for (int i = 0; i < 32; i++) {
      int hi = hexNibble(provided.charAt(i * 2));
      int lo = hexNibble(provided.charAt(i * 2 + 1));
      if ((hi | lo) < 0) {
        return null;
>>>>>>> origin/main
      }
      out[i] = (byte) ((hi << 4) | lo);
    }
    return out;
  }

  private static int hexNibble(char c) {
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    return -1;
  }

  private static @Nullable String trimToNull(@Nullable String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static @Nullable String first(@Nullable Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof String) {
      return (String) value;
    }
    if (value instanceof Collection) {
      for (Object item : (Collection<?>) value) {
        return item == null ? null : item.toString();
      }
      return null;
    }
    if (value instanceof String[]) {
      String[] array = (String[]) value;
      return array.length == 0 ? null : array[0];
    }
    return value.toString();
  }

  /** Extracts the seven Didit webhook headers in a single pass. */
  private static final class WebhookHeaders {
    final @Nullable String sig;
    final @Nullable String sigPrev;
    final @Nullable String sigV2;
    final @Nullable String sigV2Prev;
    final @Nullable String sigSimple;
    final @Nullable String sigSimplePrev;
    final @Nullable String timestamp;

    private WebhookHeaders(
        @Nullable String sig,
        @Nullable String sigPrev,
        @Nullable String sigV2,
        @Nullable String sigV2Prev,
        @Nullable String sigSimple,
        @Nullable String sigSimplePrev,
        @Nullable String timestamp) {
      this.sig = sig;
      this.sigPrev = sigPrev;
      this.sigV2 = sigV2;
      this.sigV2Prev = sigV2Prev;
      this.sigSimple = sigSimple;
      this.sigSimplePrev = sigSimplePrev;
      this.timestamp = timestamp;
    }

    boolean hasAnySignature() {
      return sig != null
          || sigPrev != null
          || sigV2 != null
          || sigV2Prev != null
          || sigSimple != null
          || sigSimplePrev != null;
    }

    static WebhookHeaders fromLookup(Function<String, @Nullable String> lookup) {
      return new WebhookHeaders(
          trimToNull(lookup.apply(SIGNATURE)),
          trimToNull(lookup.apply(SIGNATURE_PREVIOUS)),
          trimToNull(lookup.apply(SIGNATURE_V2)),
          trimToNull(lookup.apply(SIGNATURE_V2_PREVIOUS)),
          trimToNull(lookup.apply(SIGNATURE_SIMPLE)),
          trimToNull(lookup.apply(SIGNATURE_SIMPLE_PREVIOUS)),
          trimToNull(lookup.apply(TIMESTAMP)));
    }

    static WebhookHeaders fromMap(Map<String, ?> headers) {
      Objects.requireNonNull(headers, "headers");
      String sig = null;
      String sigPrev = null;
      String sigV2 = null;
      String sigV2Prev = null;
      String sigSimple = null;
      String sigSimplePrev = null;
      String timestamp = null;
      int seen = 0;
      for (Map.Entry<String, ?> entry : headers.entrySet()) {
        String key = entry.getKey();
        if (key == null) {
          continue;
        }
        int len = key.length();
        if (len == 11 && (seen & 1) == 0 && key.equalsIgnoreCase(SIGNATURE)) {
          sig = trimToNull(first(entry.getValue()));
          seen |= 1;
        } else if (len == 20 && (seen & 2) == 0 && key.equalsIgnoreCase(SIGNATURE_PREVIOUS)) {
          sigPrev = trimToNull(first(entry.getValue()));
          seen |= 2;
        } else if (len == 14 && (seen & 4) == 0 && key.equalsIgnoreCase(SIGNATURE_V2)) {
          sigV2 = trimToNull(first(entry.getValue()));
          seen |= 4;
        } else if (len == 23 && (seen & 8) == 0 && key.equalsIgnoreCase(SIGNATURE_V2_PREVIOUS)) {
          sigV2Prev = trimToNull(first(entry.getValue()));
          seen |= 8;
        } else if (len == 18 && (seen & 16) == 0 && key.equalsIgnoreCase(SIGNATURE_SIMPLE)) {
          sigSimple = trimToNull(first(entry.getValue()));
          seen |= 16;
        } else if (len == 27
            && (seen & 32) == 0
            && key.equalsIgnoreCase(SIGNATURE_SIMPLE_PREVIOUS)) {
          sigSimplePrev = trimToNull(first(entry.getValue()));
          seen |= 32;
        } else if (len == 11 && (seen & 64) == 0 && key.equalsIgnoreCase(TIMESTAMP)) {
          timestamp = trimToNull(first(entry.getValue()));
          seen |= 64;
        }
      }
      return new WebhookHeaders(
          sig, sigPrev, sigV2, sigV2Prev, sigSimple, sigSimplePrev, timestamp);
    }
  }
}
