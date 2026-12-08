package me.didit.webhooks;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The canonical JSON that {@code X-Signature-V2} signs (DESIGN 9.2): Python's {@code
 * json.dumps(shorten_floats(value), sort_keys=True, separators=(",", ":"), ensure_ascii=False)}.
 */
final class CanonicalJson {
  private static final char[] HEX_LOWER = "0123456789abcdef".toCharArray();
  private static final MathContext[] DOWN_CONTEXTS = new MathContext[18];
  private static final MathContext[] UP_CONTEXTS = new MathContext[18];
  private static final MathContext HALF_EVEN_17 = new MathContext(17, RoundingMode.HALF_EVEN);

  static {
    for (int p = 1; p <= 17; p++) {
      DOWN_CONTEXTS[p] = new MathContext(p, RoundingMode.DOWN);
      UP_CONTEXTS[p] = new MathContext(p, RoundingMode.UP);
    }
  }

  private CanonicalJson() {}

  /** Thrown for values Python could not have produced, such as NaN or lone surrogates. */
  static final class InvalidValueException extends Exception {
    private static final long serialVersionUID = 1L;

    InvalidValueException(String message) {
      super(message);
    }
  }

  static String write(JsonNode value) throws InvalidValueException {
    StringBuilder out = new StringBuilder(256);
    write(value, out, 0);
    return out.toString();
  }

  private static void write(JsonNode value, StringBuilder out, int depth)
      throws InvalidValueException {
    if (depth > 512) {
      throw new InvalidValueException("JSON nested too deeply");
    }
    if (value.isObject()) {
      List<Map.Entry<String, JsonNode>> entries = new ArrayList<>(value.properties());
      entries.sort((a, b) -> compareCodePoints(a.getKey(), b.getKey()));
      out.append('{');
      boolean first = true;
      for (Map.Entry<String, JsonNode> entry : entries) {
        if (!first) {
          out.append(',');
        }
        first = false;
        string(entry.getKey(), out);
        out.append(':');
        write(entry.getValue(), out, depth + 1);
      }
      out.append('}');
    } else if (value.isArray()) {
      out.append('[');
      boolean first = true;
      for (JsonNode item : value) {
        if (!first) {
          out.append(',');
        }
        first = false;
        write(item, out, depth + 1);
      }
      out.append(']');
    } else if (value.isTextual()) {
      string(value.textValue(), out);
    } else if (value.isNumber()) {
      number(value, out);
    } else if (value.isBoolean()) {
      out.append(value.booleanValue() ? "true" : "false");
    } else if (value.isNull()) {
      out.append("null");
    } else {
      throw new InvalidValueException("Unsupported JSON value: " + value.getNodeType());
    }
  }

  /** Orders strings by Unicode code point, like Python, not by UTF-16 code unit. */
  static int compareCodePoints(String a, String b) {
    int i = 0;
    int j = 0;
    while (i < a.length() && j < b.length()) {
      int ca = a.codePointAt(i);
      int cb = b.codePointAt(j);
      if (ca != cb) {
        return Integer.compare(ca, cb);
      }
      i += Character.charCount(ca);
      j += Character.charCount(cb);
    }
    return Integer.compare(a.length() - i, b.length() - j);
  }

  private static void string(String text, StringBuilder out) throws InvalidValueException {
    out.append('"');
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
          out.append(c).append(text.charAt(i + 1));
          i++;
          continue;
        }
        throw new InvalidValueException("Lone surrogate in a string");
      }
      if (Character.isLowSurrogate(c)) {
        throw new InvalidValueException("Lone surrogate in a string");
      }
      switch (c) {
        case '"':
          out.append("\\\"");
          break;
        case '\\':
          out.append("\\\\");
          break;
        case '\n':
          out.append("\\n");
          break;
        case '\r':
          out.append("\\r");
          break;
        case '\t':
          out.append("\\t");
          break;
        case '\b':
          out.append("\\b");
          break;
        case '\f':
          out.append("\\f");
          break;
        default:
          if (c < 0x20) {
            out.append("\\u00")
                .append(HEX_LOWER[(c >>> 4) & 0x0f])
                .append(HEX_LOWER[c & 0x0f]);
          } else {
            out.append(c);
          }
      }
    }
    out.append('"');
  }

  /**
   * Python parses a number token without a fraction or exponent as an exact integer and anything
   * else as a double; {@code shorten_floats} then turns doubles with an integral value into
   * integers.
   */
  private static void number(JsonNode value, StringBuilder out) throws InvalidValueException {
    if (value.isIntegralNumber()) {
      out.append(value.bigIntegerValue().toString());
      return;
    }
    BigDecimal decimal = value.decimalValue();
    double d = decimal.doubleValue();
    if (Double.isNaN(d) || Double.isInfinite(d)) {
      throw new InvalidValueException("Number out of range for a double: " + decimal);
    }
    if (d == Math.rint(d)) {
      out.append(new BigDecimal(d).toBigIntegerExact().toString());
      return;
    }
    out.append(pythonRepr(d));
  }

  /**
   * Python's {@code repr(float)}: the shortest digits that read back as the same double, in
   * scientific notation when the decimal exponent is below -4 or at least 16.
   */
  static String pythonRepr(double d) {
    if (d == 0) {
      return (1 / d < 0) ? "-0.0" : "0.0";
    }
    // For normal doubles whose JDK decimal representation has <= 14 significant digits,
    // adjacent 14-digit decimals are >440x wider than 1 ULP, so it is uniquely the shortest
    // round-trip decimal across all JDKs and Python without allocating BigDecimal.
    if (Math.abs(d) >= Double.MIN_NORMAL) {
      String fast = tryFastPythonRepr(d);
      if (fast != null) {
        return fast;
      }
    }
    BigDecimal shortest = shortest(d);
    String sign = shortest.signum() < 0 ? "-" : "";
    BigDecimal abs = shortest.abs();
    String digits = abs.unscaledValue().toString();
    // Strip trailing zeros from the digits while keeping the value.
    int trailing = 0;
    while (trailing < digits.length() - 1 && digits.charAt(digits.length() - 1 - trailing) == '0') {
      trailing++;
    }
    int len = digits.length() - trailing;
    int scale = abs.scale() - trailing;
    int pointPosition = len - scale;
    return formatPythonFloat(sign, digits, 0, len, pointPosition);
  }

  private static @Nullable String tryFastPythonRepr(double d) {
    String s = Double.toString(d);
    boolean neg = s.charAt(0) == '-';
    int start = neg ? 1 : 0;
    int eIdx = s.indexOf('E', start);
    int mantEnd = eIdx >= 0 ? eIdx : s.length();
    char[] buf = new char[mantEnd - start];
    int n = 0;
    int dotPos = -1;
    for (int i = start; i < mantEnd; i++) {
      char c = s.charAt(i);
      if (c == '.') {
        dotPos = i - start;
      } else {
        buf[n++] = c;
      }
    }
    int lead = 0;
    while (lead < n && buf[lead] == '0') {
      lead++;
    }
    int end = n;
    while (end > lead + 1 && buf[end - 1] == '0') {
      end--;
    }
    int sigDigits = end - lead;
    if (sigDigits > 14) {
      return null;
    }
    int baseExp = eIdx >= 0 ? Integer.parseInt(s, eIdx + 1, s.length(), 10) : 0;
    int pointPosition = baseExp + dotPos - lead;
    return formatPythonFloat(neg ? "-" : "", new String(buf, lead, sigDigits), 0, sigDigits, pointPosition);
  }

  private static String formatPythonFloat(
      String sign, String digits, int start, int end, int pointPosition) {
    int len = end - start;
    int exponent = pointPosition - 1;
    if (exponent < -4 || exponent >= 16) {
      StringBuilder out = new StringBuilder(sign.length() + len + 7).append(sign);
      out.append(digits.charAt(start));
      if (len > 1) {
        out.append('.').append(digits, start + 1, end);
      }
      out.append('e').append(exponent < 0 ? '-' : '+');
      int e = Math.abs(exponent);
      if (e < 10) {
        out.append('0');
      }
      return out.append(e).toString();
    }
    StringBuilder out = new StringBuilder(sign.length() + len + 8).append(sign);
    if (pointPosition <= 0) {
      out.append("0.");
      for (int i = 0; i < -pointPosition; i++) {
        out.append('0');
      }
      out.append(digits, start, end);
    } else if (pointPosition >= len) {
      out.append(digits, start, end);
      for (int i = len; i < pointPosition; i++) {
        out.append('0');
      }
      out.append(".0");
    } else {
      out.append(digits, start, start + pointPosition)
          .append('.')
          .append(digits, start + pointPosition, end);
    }
    return out.toString();
  }

  /**
   * The shortest decimal that reads back as {@code d}; among candidates of that length, the one
   * closest to the exact binary value, like David Gay's algorithm that Python uses.
   */
  static BigDecimal shortest(double d) {
    BigDecimal exact = new BigDecimal(d);
    for (int precision = 1; precision <= 17; precision++) {
      BigDecimal down = exact.round(DOWN_CONTEXTS[precision]);
      BigDecimal up = exact.round(UP_CONTEXTS[precision]);
      boolean downOk = Double.parseDouble(down.toString()) == d;
      boolean upOk = Double.parseDouble(up.toString()) == d;
      if (downOk && upOk) {
        int cmp = exact.subtract(down).abs().compareTo(up.subtract(exact).abs());
        if (cmp < 0) {
          return down;
        }
        if (cmp > 0) {
          return up;
        }
        BigInteger lastDown = down.unscaledValue();
        return lastDown.testBit(0) ? up : down;
      }
      if (downOk) {
        return down;
      }
      if (upOk) {
        return up;
      }
    }
    return exact.round(HALF_EVEN_17);
  }
}
