package me.didit.webhooks;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import me.didit.core.Json;
import me.didit.errors.WebhookVerificationException;
import me.didit.errors.WebhookVerificationException.Reason;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Size;

/**
 * Property-based and exhaustive boundary proofs for webhook HMAC-SHA256 verification, UTF-8
 * validation, replay-window timestamp boundaries, and canonical JSON (DESIGN 9).
 */
final class WebhookInvariantsTest {
  private static final long BASE_NOW = 1_800_000_000L;
  private static final String FIXED_SECRET = "whsec_test_jqwik_boundary_0123456789";

  private static byte[] referenceHmac(String secret, byte[] message) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return mac.doFinal(message);
  }

  private static String toHex(byte[] bytes) {
    StringBuilder sb = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
    }
    return sb.toString();
  }

  private static VerifyOptions fixedOptions(String secret, long nowSec, long toleranceSec) {
    return VerifyOptions.builder()
        .secret(secret)
        .tolerance(Duration.ofSeconds(toleranceSec))
        .clock(Clock.fixed(Instant.ofEpochSecond(nowSec), ZoneOffset.UTC))
        .build();
  }

  private static boolean jdkValidUtf8(byte[] bytes) {
    try {
      StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes));
      return true;
    } catch (CharacterCodingException e) {
      return false;
    }
  }

  private static boolean hasLoneSurrogate(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))) {
          return true;
        }
        i++;
      } else if (Character.isLowSurrogate(c)) {
        return true;
      }
    }
    return false;
  }

  @Provide
  Arbitrary<String> nonBlankSecrets() {
    return Arbitraries.strings()
        .all()
        .ofMinLength(1)
        .ofMaxLength(96)
        .filter(s -> !s.trim().isEmpty() && !hasLoneSurrogate(s))
        .map(s -> "whsec_test_" + s);
  }

  @Provide
  Arbitrary<String> utf8Text() {
    return Arbitraries.oneOf(
        Arbitraries.strings().ascii().ofMinLength(0).ofMaxLength(64),
        Arbitraries.strings()
            .all()
            .ofMinLength(0)
            .ofMaxLength(64)
            .filter(s -> !hasLoneSurrogate(s)),
        Arbitraries.of(
            "",
            "hello \"world\" \\ \n \r \t \b \f /",
            "\u0000\u0001\u001f\u007f\u2028\u2029",
            "caf\u00e9 \u4e2d\u6587 \ud83d\ude00 \ufffd"));
  }

  @Provide
  Arbitrary<byte[]> arbitraryBytes() {
    Arbitrary<byte[]> randomBytes =
        Arbitraries.bytes().array(byte[].class).ofMinSize(0).ofMaxSize(64);
    Arbitrary<byte[]> validUtf8 = utf8Text().map(s -> s.getBytes(StandardCharsets.UTF_8));
    Arbitrary<byte[]> edgeUtf8 =
        Arbitraries.of(
            new byte[0],
            new byte[] {(byte) 0x80},
            new byte[] {(byte) 0xC0, (byte) 0xAF}, // overlong 2-byte
            new byte[] {(byte) 0xC1, (byte) 0xBF}, // overlong 2-byte
            new byte[] {(byte) 0xE0, (byte) 0x80, (byte) 0x80}, // overlong 3-byte
            new byte[] {(byte) 0xE0, (byte) 0x9F, (byte) 0xBF}, // overlong 3-byte boundary
            new byte[] {(byte) 0xE0, (byte) 0xA0, (byte) 0x80}, // valid U+0800
            new byte[] {(byte) 0xED, (byte) 0x9F, (byte) 0xBF}, // valid U+D7FF
            new byte[] {(byte) 0xED, (byte) 0xA0, (byte) 0x80}, // invalid surrogate U+D800
            new byte[] {(byte) 0xED, (byte) 0xBF, (byte) 0xBF}, // invalid surrogate U+DFFF
            new byte[] {(byte) 0xF0, (byte) 0x8F, (byte) 0xBF, (byte) 0xBF}, // overlong 4-byte
            new byte[] {(byte) 0xF0, (byte) 0x90, (byte) 0x80, (byte) 0x80}, // valid U+10000
            new byte[] {(byte) 0xF4, (byte) 0x8F, (byte) 0xBF, (byte) 0xBF}, // valid U+10FFFF
            new byte[] {(byte) 0xF4, (byte) 0x90, (byte) 0x80, (byte) 0x80}, // invalid > U+10FFFF
            new byte[] {(byte) 0xF5, (byte) 0x80, (byte) 0x80, (byte) 0x80}, // invalid lead
            new byte[] {(byte) 0xC2}, // truncated 2-byte
            new byte[] {(byte) 0xE2, (byte) 0x82}, // truncated 3-byte
            new byte[] {(byte) 0xF0, (byte) 0x9F, (byte) 0x98}); // truncated 4-byte
    return Arbitraries.oneOf(randomBytes, validUtf8, edgeUtf8);
  }

  @Provide
  Arbitrary<Double> finiteDoubles() {
    Arbitrary<Double> normals = Arbitraries.doubles().ofScale(8);
    Arbitrary<Double> rawBits =
        Arbitraries.longs()
            .map(Double::longBitsToDouble)
            .filter(d -> !Double.isNaN(d) && !Double.isInfinite(d));
    Arbitrary<Double> edges =
        Arbitraries.of(
            0.0,
            -0.0,
            0.1,
            0.2,
            0.3,
            Double.MIN_VALUE,
            -Double.MIN_VALUE,
            Double.MIN_NORMAL,
            Double.MAX_VALUE,
            -Double.MAX_VALUE,
            1e-5,
            1e-4,
            1e15,
            1e16,
            1e23,
            0.30000000000000004);
    return Arbitraries.oneOf(normals, rawBits, edges);
  }

  // -- 1. HMAC & UTF-8 equivalence proofs -------------------------------------

  @Property(tries = 250)
  void hmacMatchesReferenceAndHexRoundTrips(
      @ForAll("nonBlankSecrets") String secret, @ForAll("arbitraryBytes") byte[] payload)
      throws Exception {
    byte[] expected = referenceHmac(secret, payload);
    byte[] actualBytes = Webhooks.hmacBytes(secret, payload);
    String actualHex = Webhooks.hmac(secret, payload);

    assertArrayEquals(expected, actualBytes);
    assertEquals(toHex(expected), actualHex);
    assertEquals(64, actualHex.length());
    byte[] decoded = Webhooks.decodeHex64(actualHex);
    assertNotNull(decoded);
    assertArrayEquals(expected, decoded);
  }

  @Property(tries = 500)
  void utf8ValidatorMatchesJdkDecoderExactly(@ForAll("arbitraryBytes") byte[] bytes) {
    assertEquals(jdkValidUtf8(bytes), Webhooks.isValidUtf8(bytes));
  }

  // -- 2. Round-trip validity for arbitrary UTF-8 webhook payloads ------------

  @Property(tries = 200)
  void arbitraryUtf8PayloadsVerifyRoundTripV1AndV2(
      @ForAll("nonBlankSecrets") String secret,
      @ForAll("utf8Text") String vendorData,
      @ForAll("utf8Text") String extraKey,
      @ForAll("utf8Text") String extraVal,
      @ForAll @LongRange(min = -300, max = 300) long skewSeconds) {
    long ts = BASE_NOW + skewSeconds;
    ObjectNode node = Json.nodes().objectNode();
    node.put("webhook_type", "status.updated");
    node.put("timestamp", ts);
    node.put("event_id", "evt-prop");
    node.put("vendor_data", vendorData);
    if (!extraKey.equals("timestamp") && !extraKey.equals("webhook_type")) {
      node.put(extraKey, extraVal);
    }
    byte[] raw = Json.write(node).getBytes(StandardCharsets.UTF_8);
    String sigV1 = Webhooks.hmac(secret, raw);
    String sigV2 =
        Webhooks.hmac(secret, Webhooks.canonicalJson(node).getBytes(StandardCharsets.UTF_8));
    VerifyOptions opts = fixedOptions(secret, BASE_NOW, 300);

    WebhookEvent v1 =
        Webhooks.verify(raw, Map.of("X-Signature", sigV1, "X-Timestamp", Long.toString(ts)), opts);
    assertEquals(VerifiedBy.SIGNATURE, v1.verifiedBy());
    assertTrue(v1.isBodyAuthenticated());

    WebhookEvent v2 =
        Webhooks.verify(
            raw, Map.of("X-Signature-V2", sigV2, "X-Timestamp", Long.toString(ts)), opts);
    assertEquals(VerifiedBy.SIGNATURE_V2, v2.verifiedBy());
    assertTrue(v2.isBodyAuthenticated());

    WebhookEvent parsed =
        Webhooks.verifyParsed(
            node, Map.of("X-Signature-V2", sigV2, "X-Timestamp", Long.toString(ts)), opts);
    assertEquals(VerifiedBy.SIGNATURE_V2, parsed.verifiedBy());
    assertTrue(parsed.isBodyAuthenticated());
  }

  // -- 3. 100% rejection of single-bit tamper in signature, payload, or secret -

  @Example
  void exhaustiveAll256SignatureBitFlipsRejected() {
    byte[] raw =
        ("{\"webhook_type\":\"status.updated\",\"timestamp\":"
                + BASE_NOW
                + ",\"vendor_data\":\"user-42\"}")
            .getBytes(StandardCharsets.UTF_8);
    byte[] digest = Webhooks.hmacBytes(FIXED_SECRET, raw);
    VerifyOptions opts = fixedOptions(FIXED_SECRET, BASE_NOW, 300);

    for (int bit = 0; bit < 256; bit++) {
      byte[] tampered = digest.clone();
      tampered[bit / 8] ^= (byte) (1 << (bit % 8));
      String tamperedHex = toHex(tampered);
      WebhookVerificationException ex =
          assertThrows(
              WebhookVerificationException.class,
              () -> Webhooks.verify(raw, Map.of("X-Signature", tamperedHex), opts),
              "Bit flip at signature bit " + bit + " must be rejected");
      assertEquals(Reason.INVALID_SIGNATURE, ex.reason());
    }
  }

  @Property(tries = 250)
  void singleBitSignatureTamperAlwaysRejected(
      @ForAll("nonBlankSecrets") String secret,
      @ForAll("utf8Text") String vendorData,
      @ForAll @IntRange(min = 0, max = 255) int bitIndex) {
    ObjectNode node = Json.nodes().objectNode();
    node.put("webhook_type", "status.updated");
    node.put("timestamp", BASE_NOW);
    node.put("vendor_data", vendorData);
    byte[] raw = Json.write(node).getBytes(StandardCharsets.UTF_8);
    byte[] digest = Webhooks.hmacBytes(secret, raw);
    digest[bitIndex / 8] ^= (byte) (1 << (bitIndex % 8));

    WebhookVerificationException ex =
        assertThrows(
            WebhookVerificationException.class,
            () ->
                Webhooks.verify(
                    raw,
                    Map.of("X-Signature", toHex(digest)),
                    fixedOptions(secret, BASE_NOW, 300)));
    assertEquals(Reason.INVALID_SIGNATURE, ex.reason());
  }

  @Property(tries = 250)
  void singleBitPayloadTamperAlwaysRejected(
      @ForAll("nonBlankSecrets") String secret,
      @ForAll @Size(min = 1, max = 48) String asciiPayload,
      @ForAll @IntRange(min = 0, max = 47) int charPosition,
      @ForAll @IntRange(min = 0, max = 6) int bitInAsciiChar) {
    // Keep the tampered string valid ASCII JSON so we exercise cryptographic rejection directly.
    String safe = asciiPayload.replaceAll("[^A-Za-z0-9]", "a");
    if (safe.isEmpty()) {
      safe = "a";
    }
    int targetIdx = charPosition % safe.length();
    int flipped = safe.charAt(targetIdx) ^ (1 << bitInAsciiChar);
    if (flipped < 0x20 || flipped == '"' || flipped == '\\') {
      // 'a' (0x61) stays a valid unescaped JSON string character for every bit 0..6.
      safe = safe.substring(0, targetIdx) + 'a' + safe.substring(targetIdx + 1);
    }
    String prefix =
        "{\"webhook_type\":\"status.updated\",\"timestamp\":" + BASE_NOW + ",\"vendor_data\":\"";
    String json = prefix + safe + "\"}";
    byte[] raw = json.getBytes(StandardCharsets.UTF_8);
    String sigV1 = Webhooks.hmac(secret, raw);
    String sigV2 =
        Webhooks.hmac(secret, Webhooks.canonicalJson(json).getBytes(StandardCharsets.UTF_8));

    // Flip one bit strictly inside the vendor_data string value (leaving JSON syntax valid).
    byte[] tampered = raw.clone();
    tampered[prefix.length() + targetIdx] ^= (byte) (1 << bitInAsciiChar);

    WebhookVerificationException ex =
        assertThrows(
            WebhookVerificationException.class,
            () ->
                Webhooks.verify(
                    tampered,
                    Map.of("X-Signature", sigV1, "X-Signature-V2", sigV2),
                    fixedOptions(secret, BASE_NOW, 300)));
    assertEquals(Reason.INVALID_SIGNATURE, ex.reason());
  }

  @Property(tries = 250)
  void singleBitSecretTamperAlwaysRejected(
      @ForAll("nonBlankSecrets") String secret, @ForAll @IntRange(min = 0, max = 6) int bit) {
    byte[] raw =
        ("{\"webhook_type\":\"status.updated\",\"timestamp\":" + BASE_NOW + "}")
            .getBytes(StandardCharsets.UTF_8);
    byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    // Flip a bit in an ASCII byte of the whsec_test_ prefix so the tampered secret is valid UTF-8.
    byte[] tamperedBytes = secretBytes.clone();
    tamperedBytes[0] ^= (byte) (1 << bit);
    String tamperedSecret = new String(tamperedBytes, StandardCharsets.UTF_8);
    if (tamperedSecret.trim().isEmpty() || tamperedSecret.equals(secret)) {
      return;
    }

    String sigV1 = Webhooks.hmac(secret, raw);
    String sigV2 =
        Webhooks.hmac(
            secret,
            Webhooks.canonicalJson(new String(raw, StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8));

    WebhookVerificationException ex =
        assertThrows(
            WebhookVerificationException.class,
            () ->
                Webhooks.verify(
                    raw,
                    Map.of("X-Signature", sigV1, "X-Signature-V2", sigV2),
                    fixedOptions(tamperedSecret, BASE_NOW, 300)));
    assertEquals(Reason.INVALID_SIGNATURE, ex.reason());
  }

  @Property(tries = 200)
  void malformedHexSignaturesAlwaysRejected(@ForAll String arbitraryHeader) {
    byte[] decoded = Webhooks.decodeHex64(arbitraryHeader);
    boolean isStrictHex64 = arbitraryHeader.matches("[0-9a-f]{64}");
    if (isStrictHex64) {
      assertNotNull(decoded);
      assertEquals(32, decoded.length);
    } else {
      assertNull(decoded);
    }
  }

  // -- 4. Exact timestamp replay-window boundary proofs -----------------------

  @Property(tries = 250)
  void timestampReplayWindowExactBoundaryProof(
      @ForAll @LongRange(min = 1_000_000L, max = 2_500_000_000L) long now,
      @ForAll @LongRange(min = 0L, max = 86_400L) long tolerance) {
    VerifyOptions opts = fixedOptions(FIXED_SECRET, now, tolerance);

    // Exact inclusive boundaries: now - tolerance, now, now + tolerance -> ACCEPTED
    for (long acceptedTs : new long[] {now - tolerance, now, now + tolerance}) {
      byte[] raw =
          ("{\"webhook_type\":\"status.updated\",\"timestamp\":" + acceptedTs + "}")
              .getBytes(StandardCharsets.UTF_8);
      String sig = Webhooks.hmac(FIXED_SECRET, raw);
      WebhookEvent ev =
          Webhooks.verify(
              raw, Map.of("X-Signature", sig, "X-Timestamp", Long.toString(acceptedTs)), opts);
      assertEquals(VerifiedBy.SIGNATURE, ev.verifiedBy());
    }

    // Exact outside boundaries: now - tolerance - 1 and now + tolerance + 1 -> REJECTED
    for (long rejectedTs : new long[] {now - tolerance - 1, now + tolerance + 1}) {
      byte[] raw =
          ("{\"webhook_type\":\"status.updated\",\"timestamp\":" + rejectedTs + "}")
              .getBytes(StandardCharsets.UTF_8);
      String sig = Webhooks.hmac(FIXED_SECRET, raw);
      WebhookVerificationException ex =
          assertThrows(
              WebhookVerificationException.class,
              () -> Webhooks.verify(raw, Map.of("X-Signature", sig), opts));
      assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, ex.reason());
    }
  }

  @Example
  void extremeTimestampsAndMalformedTimestampHeadersNeverOverflow() {
    VerifyOptions opts = fixedOptions(FIXED_SECRET, BASE_NOW, 300);
    // Extreme long / BigInteger timestamps never overflow subtraction.
    for (String extremeTs :
        List.of(
            Long.toString(Long.MIN_VALUE),
            Long.toString(Long.MAX_VALUE),
            "-1",
            "-99999999999999999999999999999",
            "99999999999999999999999999999")) {
      byte[] raw =
          ("{\"webhook_type\":\"status.updated\",\"timestamp\":" + extremeTs + "}")
              .getBytes(StandardCharsets.UTF_8);
      String sig = Webhooks.hmac(FIXED_SECRET, raw);
      WebhookVerificationException ex =
          assertThrows(
              WebhookVerificationException.class,
              () -> Webhooks.verify(raw, Map.of("X-Signature", sig), opts),
              "Extreme timestamp: " + extremeTs);
      assertEquals(Reason.TIMESTAMP_OUT_OF_TOLERANCE, ex.reason());
    }

    // Malformed X-Timestamp headers always produce TIMESTAMP_MISMATCH.
    byte[] validRaw =
        ("{\"webhook_type\":\"status.updated\",\"timestamp\":" + BASE_NOW + "}")
            .getBytes(StandardCharsets.UTF_8);
    String validSig = Webhooks.hmac(FIXED_SECRET, validRaw);
    for (String badHeader :
        List.of(
            "-1800000000",
            "+1800000000",
            "1800000000.0",
            "1800000000abc",
            "9".repeat(21),
            Long.toString(BASE_NOW + 1),
            BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE).toString())) {
      WebhookVerificationException ex =
          assertThrows(
              WebhookVerificationException.class,
              () ->
                  Webhooks.verify(
                      validRaw, Map.of("X-Signature", validSig, "X-Timestamp", badHeader), opts),
              "Bad X-Timestamp header: " + badHeader);
      assertEquals(Reason.TIMESTAMP_MISMATCH, ex.reason());
    }
  }

  // -- 5. Canonical JSON idempotence, key-order invariance, float round-trip --

  @Property(tries = 200)
  void canonicalJsonIsIdempotentAndKeyOrderInvariant(
      @ForAll("utf8Text") String k1,
      @ForAll("utf8Text") String k2,
      @ForAll("utf8Text") String k3,
      @ForAll("utf8Text") String v1,
      @ForAll @LongRange(min = -1_000_000_000L, max = 1_000_000_000L) long v2,
      @ForAll boolean v3,
      @ForAll long seed) {
    Map<String, JsonNode> entries = new LinkedHashMap<>();
    entries.put(k1, Json.nodes().textNode(v1));
    entries.put(k2, Json.nodes().numberNode(v2));
    entries.put(k3, Json.nodes().booleanNode(v3));

    List<String> keys = new ArrayList<>(entries.keySet());
    ObjectNode obj1 = Json.nodes().objectNode();
    for (String k : keys) {
      obj1.set(k, entries.get(k));
    }

    Collections.shuffle(keys, new Random(seed));
    ObjectNode obj2 = Json.nodes().objectNode();
    for (String k : keys) {
      obj2.set(k, entries.get(k));
    }

    String c1 = Webhooks.canonicalJson(obj1);
    String c2 = Webhooks.canonicalJson(obj2);
    assertEquals(c1, c2, "Key insertion order must not affect canonical JSON");
    assertEquals(c1, Webhooks.canonicalJson(c1), "Canonical JSON must be idempotent");
  }

  @Property(tries = 500)
  void pythonFloatReprAlwaysRoundTripsExactDouble(@ForAll("finiteDoubles") double d) {
    String repr = CanonicalJson.pythonRepr(d);
    double parsed = Double.parseDouble(repr);
    assertEquals(
        Double.doubleToLongBits(d),
        Double.doubleToLongBits(parsed),
        "Float repr did not round-trip bit-for-bit: " + d + " -> " + repr);
  }

  @Property(tries = 100)
  void loneSurrogatesInParsedPayloadsAlwaysRejected(
      @ForAll @IntRange(min = 0xD800, max = 0xDFFF) int surrogateCodeUnit) {
    ObjectNode node = Json.nodes().objectNode();
    node.put("s", "prefix" + (char) surrogateCodeUnit + "suffix");
    WebhookVerificationException ex =
        assertThrows(WebhookVerificationException.class, () -> Webhooks.canonicalJson(node));
    assertEquals(Reason.INVALID_PAYLOAD, ex.reason());
  }
}
