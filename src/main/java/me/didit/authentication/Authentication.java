package me.didit.authentication;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigInteger;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import me.didit.core.Headers;
import me.didit.core.HttpTransport;
import me.didit.core.JdkHttpTransport;
import me.didit.core.Json;
import me.didit.core.TransportResponse;
import me.didit.core.Version;
import me.didit.errors.ApiConnectionException;
import me.didit.errors.ApiStatusException;
import me.didit.errors.ApiTimeoutException;
import me.didit.errors.ConfigurationException;
import me.didit.errors.DiditException;
import me.didit.errors.TokenVerificationException;
import me.didit.errors.TokenVerificationException.Reason;
import me.didit.errors.UnexpectedResponseException;
import org.jspecify.annotations.Nullable;

/**
 * Didit Authentication for your backend (DESIGN 10). It talks to your application's issuer ({@code
 * https://<slug>.auth.didit.me} or your own domain), never with the API key.
 *
 * <pre>{@code
 * Authentication auth = Authentication.fromPublishableKey("pk_live_...");
 * AccessTokenClaims claims = auth.verifyAccessToken(bearerToken);
 * String userId = claims.subject();
 * }</pre>
 *
 * <p>Discovery and the signing keys are fetched lazily and cached as the issuer says (5 minutes
 * today, kept between 1 minute and 24 hours); a token with an unknown key id refetches the keys at
 * most once a minute. Concurrent calls share one fetch, and after a failed key fetch verifications
 * fail fast for 5 seconds before the issuer is asked again. Thread-safe: create one per issuer and
 * reuse it.
 *
 * <p>Refreshes of one session must be serialised: each refresh token works once, and reusing a
 * consumed one revokes the session.
 */
public final class Authentication {
  /** The default clock tolerance for {@code exp}, {@code nbf} and {@code iat}. */
  public static final Duration DEFAULT_LEEWAY = Duration.ofMinutes(1);

  /** The default timeout of each call to the issuer. */
  public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

  static final Duration MIN_CACHE = Duration.ofMinutes(1);
  static final Duration MAX_CACHE = Duration.ofHours(24);
  static final Duration DEFAULT_CACHE = Duration.ofMinutes(5);
  static final Duration REFETCH_INTERVAL = Duration.ofMinutes(1);
  static final Duration FAILED_FETCH_BACKOFF = Duration.ofSeconds(5);
  private static final int MAX_TOKEN_LENGTH = 16384;
  private static final Pattern BASE64URL = Pattern.compile("[A-Za-z0-9_-]+");
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final ObjectMapper STRICT =
      JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

  private final String issuer;
  private final @Nullable String clientId;
  private final Duration leeway;
  private final Duration timeout;
  private final HttpTransport transport;
  private final Clock clock;

  private final Object lock = new Object();
  private @Nullable Discovery discovery;
  private Instant discoveryExpiry = Instant.MIN;
  private @Nullable CompletableFuture<Discovery> discoveryFetch;
  private Map<String, ECPublicKey> keys = Map.of();
  private Instant keysExpiry = Instant.MIN;
  private Instant lastKeysFetch = Instant.MIN;
  private @Nullable CompletableFuture<Map<String, ECPublicKey>> keysFetch;
  private @Nullable RuntimeException keysFailure;
  private Instant keysRetryAfter = Instant.MIN;

  private Authentication(Builder b, String issuer) {
    this.issuer = issuer;
    this.clientId = b.clientId;
    this.leeway = b.leeway;
    this.timeout = b.timeout;
    this.clock = b.clock;
    HttpTransport t = b.transport;
    if (t == null) {
      if (b.httpClient != null) {
        t = new JdkHttpTransport(b.httpClient);
      } else if (timeout.equals(DEFAULT_TIMEOUT)) {
        t = sharedDefaultTransport();
      } else {
        t = JdkHttpTransport.create(timeout);
      }
    }
    this.transport = t;
  }

  HttpTransport transport() {
    return transport;
  }

  /**
   * Authentication for an issuer, with the defaults.
   *
   * @param issuer for example {@code https://acme.auth.didit.me}
   * @return the client
   * @throws ConfigurationException when the issuer is not an https URL (http only for localhost)
   */
  public static Authentication create(String issuer) {
    return builder().issuer(issuer).build();
  }

  /**
   * Authentication for the issuer a publishable key names.
   *
   * @param publishableKey {@code pk_live_...} or {@code pk_test_...}
   * @return the client
   * @throws ConfigurationException when the key is malformed
   */
  public static Authentication fromPublishableKey(String publishableKey) {
    return builder().publishableKey(publishableKey).build();
  }

  /**
   * Returns an empty builder.
   *
   * @return a new builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * The issuer, without a trailing slash.
   *
   * @return the issuer
   */
  public String issuer() {
    return issuer;
  }

  // -- helpers -------------------------------------------------------------------

  /**
   * A new PKCE pair (S256): keep the verifier, send the challenge with the sign-in.
   *
   * @return the pair
   */
  public static Pkce createPkce() {
    String verifier = randomToken();
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  /**
   * A new random {@code state} for the sign-in request (43 URL-safe characters).
   *
   * @return the state
   */
  public static String createState() {
    return randomToken();
  }

  /**
   * A new random {@code nonce} for the sign-in request (43 URL-safe characters).
   *
   * @return the nonce
   */
  public static String createNonce() {
    return randomToken();
  }

  private static String randomToken() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  // -- token verification -----------------------------------------------------

  /**
   * Verifies an access token; the audience, when the client id is configured, must contain it.
   *
   * @param token the Bearer token
   * @return the verified claims
   * @throws TokenVerificationException when the token is not valid
   * @throws DiditException when the issuer's keys cannot be fetched
   */
  public AccessTokenClaims verifyAccessToken(String token) {
    return await(verifyAccessTokenAsync(token, null));
  }

  /**
   * Verifies an access token for an audience.
   *
   * @param token the Bearer token
   * @param audience the expected audience (your application id), or {@code null} for the configured
   *     client id
   * @return the verified claims
   * @throws TokenVerificationException when the token is not valid
   * @throws DiditException when the issuer's keys cannot be fetched
   */
  public AccessTokenClaims verifyAccessToken(String token, @Nullable String audience) {
    return await(verifyAccessTokenAsync(token, audience));
  }

  /**
   * Verifies an access token for an audience.
   *
   * @param token the Bearer token
   * @param audience the expected audience, or {@code null} for the configured client id
   * @return a future completed with the verified claims
   */
  public CompletableFuture<AccessTokenClaims> verifyAccessTokenAsync(
      String token, @Nullable String audience) {
    return verifyAsync(token, true, audience == null ? clientId : audience, null)
        .thenApply(AccessTokenClaims::new);
  }

  /**
   * Verifies an ID token for the configured client id.
   *
   * @param token the ID token
   * @param nonce the nonce sent with the sign-in, or {@code null} for a token without one (after a
   *     refresh)
   * @return the verified claims
   * @throws TokenVerificationException when the token is not valid
   * @throws ConfigurationException when no client id is configured
   */
  public IdTokenClaims verifyIdToken(String token, @Nullable String nonce) {
    return verifyIdToken(token, nonce, null);
  }

  /**
   * Verifies an ID token.
   *
   * @param token the ID token
   * @param nonce the nonce sent with the sign-in, or {@code null} for a token without one (after a
   *     refresh)
   * @param audience your application id, or {@code null} for the configured client id
   * @return the verified claims
   * @throws TokenVerificationException when the token is not valid
   * @throws ConfigurationException when no audience is given or configured
   */
  public IdTokenClaims verifyIdToken(
      String token, @Nullable String nonce, @Nullable String audience) {
    return await(verifyIdTokenAsync(token, nonce, audience));
  }

  /**
   * Verifies an ID token.
   *
   * @param token the ID token
   * @param nonce the nonce sent with the sign-in, or {@code null} for a token without one (after a
   *     refresh)
   * @param audience your application id, or {@code null} for the configured client id
   * @return a future completed with the verified claims
   */
  public CompletableFuture<IdTokenClaims> verifyIdTokenAsync(
      String token, @Nullable String nonce, @Nullable String audience) {
    String expected = audience == null ? clientId : audience;
    if (expected == null || expected.isEmpty()) {
      return CompletableFuture.failedFuture(
          new ConfigurationException(
              "Verifying an ID token needs the audience: pass it or set clientId"));
    }
    return verifyAsync(token, false, expected, nonce).thenApply(IdTokenClaims::new);
  }

  private CompletableFuture<ObjectNode> verifyAsync(
      String token, boolean access, @Nullable String audience, @Nullable String nonce) {
    ParsedToken parsed;
    try {
      parsed = ParsedToken.parse(token, access);
    } catch (TokenVerificationException e) {
      return CompletableFuture.failedFuture(e);
    }
    return keyAsync(parsed.kid)
        .thenApply(
            key -> {
              parsed.verifySignature(key);
              ObjectNode claims = parsed.claims();
              checkClaims(claims, audience, nonce, access);
              return claims;
            });
  }

  private void checkClaims(
      ObjectNode claims, @Nullable String audience, @Nullable String nonce, boolean access) {
    JsonNode iss = claims.get("iss");
    if (iss == null || !iss.isTextual() || !iss.textValue().equals(issuer)) {
      throw new TokenVerificationException(
          Reason.INVALID_ISSUER, "The token's issuer is not " + issuer);
    }
    JsonNode sub = claims.get("sub");
    if (sub == null || !sub.isTextual() || sub.textValue().isEmpty()) {
      throw new TokenVerificationException(Reason.MISSING_CLAIM, "The token has no subject");
    }
    double now = clock.instant().toEpochMilli() / 1000.0;
    double leewaySeconds = leeway.toMillis() / 1000.0;
    JsonNode exp = claims.get("exp");
    JsonNode iat = claims.get("iat");
    if (exp == null || !exp.isNumber()) {
      throw new TokenVerificationException(Reason.MISSING_CLAIM, "The token has no expiry");
    }
    if (iat == null || !iat.isNumber()) {
      throw new TokenVerificationException(Reason.MISSING_CLAIM, "The token has no issue time");
    }
    if (now >= exp.asDouble() + leewaySeconds) {
      throw new TokenVerificationException(Reason.EXPIRED, "The token has expired");
    }
    JsonNode nbf = claims.get("nbf");
    if (nbf != null && !nbf.isNull()) {
      if (!nbf.isNumber()) {
        throw new TokenVerificationException(Reason.MALFORMED, "The token's nbf is not a number");
      }
      if (nbf.asDouble() > now + leewaySeconds) {
        throw new TokenVerificationException(Reason.NOT_YET_VALID, "The token is not valid yet");
      }
    }
    if (iat.asDouble() > now + leewaySeconds) {
      throw new TokenVerificationException(
          Reason.INVALID_ISSUED_AT, "The token was issued in the future");
    }
    if (audience != null && !TokenClaims.audiences(claims).contains(audience)) {
      throw new TokenVerificationException(
          Reason.INVALID_AUDIENCE, "The token is not for audience " + audience);
    }
    if (!access) {
      // Without an expected nonce (a refreshed ID token) the token must not carry one either.
      JsonNode actual = claims.get("nonce");
      boolean ok =
          nonce == null
              ? actual == null || actual.isNull()
              : actual != null
                  && actual.isTextual()
                  && MessageDigest.isEqual(
                      actual.textValue().getBytes(StandardCharsets.UTF_8),
                      nonce.getBytes(StandardCharsets.UTF_8));
      if (!ok) {
        throw new TokenVerificationException(
            Reason.INVALID_NONCE, "The token's nonce does not match");
      }
    }
  }

  /** A JWT split into its parts, header checked. */
  static final class ParsedToken {
    final String kid;
    final byte[] signingInput;
    final byte[] signature;
    final String payload;

    private ParsedToken(String kid, byte[] signingInput, byte[] signature, String payload) {
      this.kid = kid;
      this.signingInput = signingInput;
      this.signature = signature;
      this.payload = payload;
    }

    static ParsedToken parse(String token, boolean access) {
      if (token.length() > MAX_TOKEN_LENGTH) {
        throw malformed("The token is too long");
      }
      String[] parts = token.split("\\.", -1);
      if (parts.length != 3) {
        throw malformed("A JWT has three parts");
      }
      for (String part : parts) {
        if (!BASE64URL.matcher(part).matches()) {
          throw malformed("A JWT part is not base64url");
        }
      }
      ObjectNode header = object(decode(parts[0]));
      JsonNode alg = header.get("alg");
      if (alg == null || !alg.isTextual() || !alg.textValue().equals("ES256")) {
        throw new TokenVerificationException(
            Reason.UNSUPPORTED_ALGORITHM, "Only ES256 tokens are accepted");
      }
      if (header.has("crit")) {
        throw malformed("The token has critical header parameters");
      }
      JsonNode typ = header.get("typ");
      String type =
          typ != null && typ.isTextual() ? typ.textValue().toLowerCase(Locale.ROOT) : null;
      boolean typeOk =
          access
              ? "at+jwt".equals(type) || "application/at+jwt".equals(type)
              : type == null || "jwt".equals(type) || "application/jwt".equals(type);
      if (!typeOk || (typ != null && !typ.isTextual())) {
        throw new TokenVerificationException(
            Reason.INVALID_TYPE,
            access ? "Not an access token (typ at+jwt)" : "Not an ID token (typ JWT)");
      }
      JsonNode kid = header.get("kid");
      if (kid == null || !kid.isTextual() || kid.textValue().isEmpty()) {
        throw malformed("The token has no key id");
      }
      byte[] signature = bytes(parts[2]);
      if (signature.length != 64) {
        throw new TokenVerificationException(
            Reason.INVALID_SIGNATURE, "An ES256 signature is 64 bytes");
      }
      byte[] input = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
      return new ParsedToken(kid.textValue(), input, signature, decode(parts[1]));
    }

    void verifySignature(ECPublicKey key) {
      // r and s must be in [1, n-1]; some JDKs (CVE-2022-21449) accepted r = s = 0.
      BigInteger order = key.getParams().getOrder();
      BigInteger r = new BigInteger(1, Arrays.copyOfRange(signature, 0, 32));
      BigInteger s = new BigInteger(1, Arrays.copyOfRange(signature, 32, 64));
      if (r.signum() == 0
          || s.signum() == 0
          || r.compareTo(order) >= 0
          || s.compareTo(order) >= 0) {
        throw new TokenVerificationException(
            Reason.INVALID_SIGNATURE, "The signature does not match");
      }
      try {
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(key);
        verifier.update(signingInput);
        if (!verifier.verify(signature)) {
          throw new TokenVerificationException(
              Reason.INVALID_SIGNATURE, "The signature does not match");
        }
      } catch (GeneralSecurityException e) {
        throw new TokenVerificationException(
            Reason.INVALID_SIGNATURE, "The signature does not match");
      }
    }

    ObjectNode claims() {
      return object(payload);
    }

    private static byte[] bytes(String part) {
      try {
        return Base64.getUrlDecoder().decode(part);
      } catch (IllegalArgumentException e) {
        throw malformed("A JWT part is not base64url");
      }
    }

    private static String decode(String part) {
      try {
        return StandardCharsets.UTF_8
            .newDecoder()
            .decode(java.nio.ByteBuffer.wrap(bytes(part)))
            .toString();
      } catch (java.nio.charset.CharacterCodingException e) {
        throw malformed("A JWT part is not base64url UTF-8");
      }
    }

    private static ObjectNode object(String json) {
      try (JsonParser parser = STRICT.createParser(json)) {
        JsonNode node = STRICT.readTree(parser);
        if (node == null || !node.isObject() || parser.nextToken() != null) {
          throw malformed("A JWT part is not a JSON object");
        }
        return (ObjectNode) node;
      } catch (IOException e) {
        throw malformed("A JWT part is not valid JSON");
      }
    }

    private static TokenVerificationException malformed(String message) {
      return new TokenVerificationException(Reason.MALFORMED, message);
    }
  }

  // -- discovery and keys --------------------------------------------------------

  /** The parts of the discovery document the SDK uses. */
  static final class Discovery {
    final URI tokenEndpoint;
    final URI jwksUri;

    Discovery(URI tokenEndpoint, URI jwksUri) {
      this.tokenEndpoint = tokenEndpoint;
      this.jwksUri = jwksUri;
    }
  }

  /** The cached discovery document; concurrent callers share one fetch. */
  CompletableFuture<Discovery> discoveryAsync() {
    CompletableFuture<Void> start;
    CompletableFuture<Discovery> fetch;
    synchronized (lock) {
      Discovery cached = discovery;
      if (cached != null && clock.instant().isBefore(discoveryExpiry)) {
        return CompletableFuture.completedFuture(cached);
      }
      if (discoveryFetch != null) {
        return discoveryFetch.copy();
      }
      // The fetch starts once it is registered, so a transport that answers at once still finds
      // discoveryFetch set when it clears it.
      start = new CompletableFuture<>();
      URI uri = URI.create(issuer + "/.well-known/openid-configuration");
      fetch =
          start
              .thenCompose(ignored -> send("GET", uri, Map.of(), new byte[0]))
              .thenApply(
                  response -> {
                    ObjectNode doc = jsonObject(response, "the discovery document");
                    Discovery parsed = parseDiscovery(doc);
                    synchronized (lock) {
                      discovery = parsed;
                      discoveryExpiry = clock.instant().plus(cacheLifetime(response.headers()));
                    }
                    return parsed;
                  })
              .whenComplete(
                  (parsed, error) -> {
                    synchronized (lock) {
                      discoveryFetch = null;
                    }
                  });
      discoveryFetch = fetch;
    }
    start.complete(null);
    return fetch.copy();
  }

  private Discovery parseDiscovery(ObjectNode doc) {
    JsonNode iss = doc.get("issuer");
    if (iss == null || !iss.isTextual()) {
      throw new UnexpectedResponseException("The discovery document has no issuer");
    }
    if (!iss.textValue().equals(issuer)) {
      throw new ConfigurationException(
          "The discovery document names another issuer (" + iss.textValue() + ")");
    }
    URI base = URI.create(issuer + "/");
    URI tokenEndpoint = URI.create(issuer + "/token/");
    JsonNode token = doc.get("token_endpoint");
    if (token != null && token.isTextual()) {
      URI candidate = base.resolve(token.textValue());
      if (!Issuers.origin(candidate).equals(Issuers.origin(base))) {
        throw new ConfigurationException("The token endpoint is not on the issuer's origin");
      }
      tokenEndpoint = candidate;
    }
    URI jwks = URI.create(issuer + "/.well-known/jwks.json");
    JsonNode jwksUri = doc.get("jwks_uri");
    if (jwksUri != null && jwksUri.isTextual()) {
      URI candidate = base.resolve(jwksUri.textValue());
      String scheme =
          candidate.getScheme() == null ? "" : candidate.getScheme().toLowerCase(Locale.ROOT);
      boolean httpIssuer = "http".equalsIgnoreCase(base.getScheme());
      if (!scheme.equals("https") && !(httpIssuer && scheme.equals("http"))) {
        throw new ConfigurationException("The JWKS URI must use https");
      }
      jwks = candidate;
    }
    return new Discovery(tokenEndpoint, jwks);
  }

  /**
   * The key for a key id. The keys are fetched when they expire, or for an unknown key id at most
   * once a minute; concurrent callers share one fetch, and a failed fetch is answered from memory
   * for {@link #FAILED_FETCH_BACKOFF} so an issuer outage does not turn every request into a fetch.
   */
  CompletableFuture<ECPublicKey> keyAsync(String kid) {
    Instant now = clock.instant();
    CompletableFuture<Void> start = null;
    CompletableFuture<Map<String, ECPublicKey>> fetch;
    synchronized (lock) {
      ECPublicKey key = keys.get(kid);
      if (key != null && now.isBefore(keysExpiry)) {
        return CompletableFuture.completedFuture(key);
      }
      fetch = keysFetch;
      if (fetch == null) {
        boolean expired = !now.isBefore(keysExpiry);
        if (!expired && now.isBefore(lastKeysFetch.plus(REFETCH_INTERVAL))) {
          return CompletableFuture.failedFuture(unknownKey());
        }
        RuntimeException failed = keysFailure;
        if (failed != null && now.isBefore(keysRetryAfter)) {
          return CompletableFuture.failedFuture(failed);
        }
        lastKeysFetch = now;
        start = new CompletableFuture<>();
        fetch = start.thenCompose(ignored -> fetchKeys());
        keysFetch = fetch;
      }
    }
    if (start != null) {
      start.complete(null);
    }
    return fetch.thenApply(
        parsed -> {
          ECPublicKey key = parsed.get(kid);
          if (key == null) {
            throw unknownKey();
          }
          return key;
        });
  }

  private CompletableFuture<Map<String, ECPublicKey>> fetchKeys() {
    return discoveryAsync()
        .thenCompose(d -> send("GET", d.jwksUri, Map.of(), new byte[0]))
        .thenApply(
            response -> {
              ObjectNode doc = jsonObject(response, "the key set");
              Map<String, ECPublicKey> parsed = parseKeys(doc);
              synchronized (lock) {
                keys = parsed;
                keysExpiry = clock.instant().plus(cacheLifetime(response.headers()));
                keysFailure = null;
              }
              return parsed;
            })
        .whenComplete(
            (parsed, error) -> {
              synchronized (lock) {
                keysFetch = null;
                if (error != null) {
                  keysFailure = failure(error);
                  keysRetryAfter = clock.instant().plus(FAILED_FETCH_BACKOFF);
                }
              }
            });
  }

  private static TokenVerificationException unknownKey() {
    return new TokenVerificationException(Reason.UNKNOWN_KEY, "No published key has this key id");
  }

  static Map<String, ECPublicKey> parseKeys(ObjectNode doc) {
    Map<String, ECPublicKey> out = new HashMap<>();
    JsonNode list = doc.get("keys");
    if (list == null || !list.isArray()) {
      throw new UnexpectedResponseException("The key set has no keys");
    }
    for (JsonNode jwk : list) {
      if (!jwk.isObject()
          || !"EC".equals(jwk.path("kty").asText())
          || !"P-256".equals(jwk.path("crv").asText())
          || !jwk.path("kid").isTextual()
          || (jwk.has("use") && !"sig".equals(jwk.path("use").asText()))
          || (jwk.has("alg") && !"ES256".equals(jwk.path("alg").asText()))) {
        continue;
      }
      try {
        out.put(jwk.get("kid").textValue(), ecKey(jwk.path("x").asText(), jwk.path("y").asText()));
      } catch (GeneralSecurityException | IllegalArgumentException e) {
        // Skip a key that is not a valid P-256 point.
      }
    }
    return Collections.unmodifiableMap(out);
  }

  static ECPublicKey ecKey(String x, String y) throws GeneralSecurityException {
    byte[] xb = Base64.getUrlDecoder().decode(x);
    byte[] yb = Base64.getUrlDecoder().decode(y);
    if (xb.length != 32 || yb.length != 32) {
      throw new GeneralSecurityException("P-256 coordinates are 32 bytes");
    }
    java.security.AlgorithmParameters params = java.security.AlgorithmParameters.getInstance("EC");
    params.init(new java.security.spec.ECGenParameterSpec("secp256r1"));
    ECParameterSpec spec = params.getParameterSpec(ECParameterSpec.class);
    BigInteger px = new BigInteger(1, xb);
    BigInteger py = new BigInteger(1, yb);
    BigInteger p = ((ECFieldFp) spec.getCurve().getField()).getP();
    BigInteger a = spec.getCurve().getA();
    BigInteger b = spec.getCurve().getB();
    if (px.compareTo(p) >= 0
        || py.compareTo(p) >= 0
        || !py.pow(2).mod(p).equals(px.pow(3).add(a.multiply(px)).add(b).mod(p))) {
      throw new GeneralSecurityException("The point is not on P-256");
    }
    return (ECPublicKey)
        KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(px, py), spec));
  }

  /**
   * {@code max-age} minus {@code Age}, 5 minutes when absent, kept between 1 minute and 24 hours;
   * {@code no-store} and {@code no-cache} give the 1-minute minimum.
   */
  static Duration cacheLifetime(Headers headers) {
    Duration lifetime = DEFAULT_CACHE;
    String cacheControl = headers.firstValue("Cache-Control").orElse("").toLowerCase(Locale.ROOT);
    boolean noStore = false;
    for (String directive : cacheControl.split(",", -1)) {
      String d = directive.trim();
      if (d.equals("no-store") || d.equals("no-cache")) {
        noStore = true;
      } else if (d.startsWith("max-age=")) {
        try {
          lifetime = Duration.ofSeconds(Long.parseLong(d.substring("max-age=".length()).trim()));
        } catch (NumberFormatException e) {
          lifetime = DEFAULT_CACHE;
        }
      }
    }
    if (noStore) {
      lifetime = Duration.ZERO;
    } else {
      Optional<String> age = headers.firstValue("Age");
      if (age.isPresent()) {
        try {
          lifetime = lifetime.minusSeconds(Long.parseLong(age.get().trim()));
        } catch (NumberFormatException e) {
          // Ignore a malformed Age.
        }
      }
    }
    if (lifetime.compareTo(MIN_CACHE) < 0) {
      return MIN_CACHE;
    }
    return lifetime.compareTo(MAX_CACHE) > 0 ? MAX_CACHE : lifetime;
  }

  // -- runtime calls -------------------------------------------------------------

  /**
   * Exchanges an authorization code for tokens ({@code POST token/}).
   *
   * @param code the {@code code} from the redirect
   * @param codeVerifier the PKCE verifier of this sign-in
   * @param redirectUri the redirect URI of the sign-in request
   * @return the tokens
   * @throws me.didit.errors.BadRequestException with {@code invalid_grant} for a bad or used code
   */
  public TokenResponse exchangeCode(String code, String codeVerifier, String redirectUri) {
    return await(exchangeCodeAsync(code, codeVerifier, redirectUri));
  }

  /**
   * Exchanges an authorization code for tokens.
   *
   * @param code the {@code code} from the redirect
   * @param codeVerifier the PKCE verifier of this sign-in
   * @param redirectUri the redirect URI of the sign-in request
   * @return a future completed with the tokens
   */
  public CompletableFuture<TokenResponse> exchangeCodeAsync(
      String code, String codeVerifier, String redirectUri) {
    Map<String, String> form = new LinkedHashMap<>();
    form.put("grant_type", "authorization_code");
    form.put("code", code);
    form.put("code_verifier", codeVerifier);
    form.put("redirect_uri", redirectUri);
    return token(form);
  }

  /**
   * Exchanges a refresh token for new tokens ({@code POST token/}). Serialise refreshes of one
   * session: reusing a consumed refresh token revokes the session.
   *
   * @param refreshToken the refresh token
   * @return the new tokens, including a new refresh token
   * @throws me.didit.errors.BadRequestException with {@code invalid_grant} for a bad, used or
   *     expired refresh token
   */
  public TokenResponse refresh(String refreshToken) {
    return await(refreshAsync(refreshToken));
  }

  /**
   * Exchanges a refresh token for new tokens.
   *
   * @param refreshToken the refresh token
   * @return a future completed with the new tokens
   */
  public CompletableFuture<TokenResponse> refreshAsync(String refreshToken) {
    Map<String, String> form = new LinkedHashMap<>();
    form.put("grant_type", "refresh_token");
    form.put("refresh_token", refreshToken);
    return token(form);
  }

  private CompletableFuture<TokenResponse> token(Map<String, String> form) {
    if (clientId != null) {
      form.put("client_id", clientId);
    }
    StringBuilder body = new StringBuilder();
    for (Map.Entry<String, String> field : form.entrySet()) {
      if (body.length() > 0) {
        body.append('&');
      }
      body.append(URLEncoder.encode(field.getKey(), StandardCharsets.UTF_8))
          .append('=')
          .append(URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8));
    }
    byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
    Set<String> formSecrets = new LinkedHashSet<>(4);
    for (String key : List.of("refresh_token", "code", "code_verifier")) {
      addSecret(formSecrets, form.get(key));
    }
    return discoveryAsync()
        .thenCompose(
            d ->
                send(
                    "POST",
                    d.tokenEndpoint,
                    Map.of("Content-Type", "application/x-www-form-urlencoded"),
                    bytes,
                    List.copyOf(formSecrets),
                    false,
                    true))
        .thenApply(
            response -> new TokenResponse(jsonObject(response, "the token response", false, true)));
  }

  /**
   * Reads the session of an access token ({@code GET session/}): a live check that also catches
   * revoked sessions. The runtime rate-limits this per IP; do not call it on every request.
   *
   * @param accessToken the access token
   * @return the session
   * @throws me.didit.errors.AuthenticationException when the token or session is no longer valid
   */
  public AuthenticationSession getSession(String accessToken) {
    return await(getSessionAsync(accessToken));
  }

  /**
   * Reads the session of an access token.
   *
   * @param accessToken the access token
   * @return a future completed with the session
   */
  public CompletableFuture<AuthenticationSession> getSessionAsync(String accessToken) {
    return send("GET", runtime("session/"), bearer(accessToken), new byte[0], List.of(), false, true)
        .thenApply(
            response ->
                new AuthenticationSession(jsonObject(response, "the session", false, true)));
  }

  /**
   * Signs the user out everywhere the session is used ({@code DELETE session/}).
   *
   * @param accessToken the access token
   */
  public void revokeSession(String accessToken) {
    await(revokeSessionAsync(accessToken));
  }

  /**
   * Signs the user out.
   *
   * @param accessToken the access token
   * @return a future completed when the session is revoked
   */
  public CompletableFuture<Void> revokeSessionAsync(String accessToken) {
    return send(
            "DELETE",
            runtime("session/"),
            bearer(accessToken),
            new byte[0],
            List.of(),
            false,
            true)
        .thenAccept(Authentication::closeQuietly);
  }

  /**
   * Starts a step-up verification before a sensitive action ({@code POST step-up/}). When {@link
   * StepUp#required()} is false no rule applies; otherwise send the user to {@link
   * StepUp#verificationUrl()} and act only once {@link #retrieveStepUp} says approved.
   *
   * @param accessToken the user's access token
   * @param params the action, amount and return URL
   * @return the step-up
   */
  public StepUp createStepUp(String accessToken, StepUpParams params) {
    return await(createStepUpAsync(accessToken, params));
  }

  /**
   * Starts a step-up verification.
   *
   * @param accessToken the user's access token
   * @param params the action, amount and return URL
   * @return a future completed with the step-up
   */
  public CompletableFuture<StepUp> createStepUpAsync(String accessToken, StepUpParams params) {
    ObjectNode body = Json.nodes().objectNode();
    body.put("action", params.action());
    params.amount().ifPresent(a -> body.put("amount", a));
    params.currency().ifPresent(c -> body.put("currency", c));
    params.returnTo().ifPresent(r -> body.put("return_to", r));
    return send(
            "POST",
            runtime("step-up/"),
            jsonHeaders(accessToken),
            jsonBody(body),
            List.of(),
            false,
            true)
        .thenApply(response -> new StepUp(jsonObject(response, "the step-up", false, true)));
  }

  /**
   * Reads a step-up ({@code GET step-up/{id}/}) with a token of the same session.
   *
   * @param accessToken the user's access token
   * @param stepUpId the step-up id
   * @return the step-up
   */
  public StepUp retrieveStepUp(String accessToken, String stepUpId) {
    return await(retrieveStepUpAsync(accessToken, stepUpId));
  }

  /**
   * Reads a step-up.
   *
   * @param accessToken the user's access token
   * @param stepUpId the step-up id
   * @return a future completed with the step-up
   */
  public CompletableFuture<StepUp> retrieveStepUpAsync(String accessToken, String stepUpId) {
    if (stepUpId.isEmpty() || stepUpId.equals(".") || stepUpId.equals("..")) {
      return CompletableFuture.failedFuture(
          new ConfigurationException("The step-up id must not be empty, '.' or '..'"));
    }
    String encoded = URLEncoder.encode(stepUpId, StandardCharsets.UTF_8).replace("+", "%20");
    URI uri = runtime("step-up/" + encoded + "/");
    return send("GET", uri, bearer(accessToken), new byte[0], List.of(), false, true)
        .thenApply(response -> new StepUp(jsonObject(response, "the step-up", false, true)));
  }

  /**
   * Approves or denies a pending agent request ({@code POST agents/consent/}). When the application
   * demands a human passkey, first call {@link #createAgentApprovalOptions}, run WebAuthn in the
   * browser and pass the JSON-serialised assertion within 300 seconds. Needs a session created in
   * the last five minutes (else 403 {@code reauthentication_required}); a missing assertion is 403
   * {@code passkey_required} and a bad one 400 {@code invalid_grant}. The challenge and assertion
   * are never logged and the call is never retried.
   *
   * @param accessToken the approving person's access token
   * @param params the challenge, decision and optional assertion, scopes, organizations, lifetime
   * @return the approval ({@code code}, {@code redirect_uri}, {@code state}) or the denial
   */
  public AgentConsent submitAgentConsent(String accessToken, AgentConsentParams params) {
    return await(submitAgentConsentAsync(accessToken, params));
  }

  /**
   * Approves or denies a pending agent request.
   *
   * @param accessToken the approving person's access token
   * @param params the challenge, decision and optional assertion, scopes, organizations, lifetime
   * @return a future completed with the approval or the denial
   */
  public CompletableFuture<AgentConsent> submitAgentConsentAsync(
      String accessToken, AgentConsentParams params) {
    ObjectNode body = params.toJson();
    List<String> secrets = new java.util.ArrayList<>();
    secrets.add(accessToken);
    secrets.add(body.path("challenge").asText());
    // Written exactly once: these bytes are sent, and the secrets are read from them, so a POJO
    // nested in
    // the assertion is never serialized a second time.
    byte[] sent;
    try {
      sent = jsonBody(body);
      collectStrings(Json.parse(sent).path("assertion"), secrets);
    } catch (RuntimeException | StackOverflowError e) {
      // A serializer's message may hold a credential: fixed message, no cause.
      return CompletableFuture.failedFuture(
          new ConfigurationException("Could not encode the agent consent request"));
    }
    return send("POST", runtime("agents/consent/"), jsonHeaders(accessToken), sent, secrets)
        .thenApply(
            response ->
                redactingUnexpected(
                    () -> new AgentConsent(jsonObject(response, "the agent consent", true, true))));
  }

  /**
   * Gets fresh WebAuthn options for a pending agent request ({@code POST agents/consent/passkey/}),
   * bound to the signed-in person. No enrolled passkey is 400 {@code passkey_required}. Needs a
   * session created in the last five minutes. The challenge is never logged and the call is never
   * retried.
   *
   * @param accessToken the approving person's access token
   * @param challenge the pending agent request secret
   * @return the options
   */
  public AgentApprovalOptions createAgentApprovalOptions(String accessToken, String challenge) {
    return await(createAgentApprovalOptionsAsync(accessToken, challenge));
  }

  /**
   * Gets fresh WebAuthn options for a pending agent request.
   *
   * @param accessToken the approving person's access token
   * @param challenge the pending agent request secret
   * @return a future completed with the options
   */
  public CompletableFuture<AgentApprovalOptions> createAgentApprovalOptionsAsync(
      String accessToken, String challenge) {
    if (challenge.isEmpty() || challenge.length() > 128) {
      return CompletableFuture.failedFuture(
          new ConfigurationException("The challenge must be 1 to 128 characters"));
    }
    ObjectNode body = Json.nodes().objectNode();
    body.put("challenge", challenge);
    List<String> secrets = List.of(accessToken, challenge);
    byte[] sent;
    try {
      sent = jsonBody(body);
    } catch (RuntimeException e) {
      // A serializer's message may hold the challenge: fixed message, no cause.
      return CompletableFuture.failedFuture(
          new ConfigurationException("Could not encode the agent consent request"));
    }
    return send("POST", runtime("agents/consent/passkey/"), jsonHeaders(accessToken), sent, secrets)
        .thenApply(
            response ->
                redactingUnexpected(
                    () ->
                        new AgentApprovalOptions(
                            jsonObject(response, "the approval options", true, true))));
  }

  private static Map<String, String> jsonHeaders(String accessToken) {
    Map<String, String> headers = new LinkedHashMap<>(bearer(accessToken));
    headers.put("Content-Type", "application/json");
    return headers;
  }

  private static byte[] jsonBody(ObjectNode body) {
    return Json.write(body).getBytes(StandardCharsets.UTF_8);
  }

  private URI runtime(String path) {
    return URI.create(issuer + "/" + path);
  }

  private static Map<String, String> bearer(String accessToken) {
    Objects.requireNonNull(accessToken, "accessToken");
    return Map.of("Authorization", "Bearer " + accessToken);
  }

  private CompletableFuture<TransportResponse> send(
      String method, URI uri, Map<String, String> extraHeaders, byte[] body) {
    return send(method, uri, extraHeaders, body, List.of(), false, false);
  }

  private CompletableFuture<TransportResponse> send(
      String method, URI uri, Map<String, String> extraHeaders, byte[] body, List<String> secrets) {
    boolean strictConsent = !secrets.isEmpty();
    return send(method, uri, extraHeaders, body, secrets, strictConsent, strictConsent);
  }

  /**
   * Sends the request. Error responses preserve status and unrelated OAuth details while redacting
   * effective request credentials from bodies, headers, request IDs and diagnostic paths. When
   * {@code strictConsent} is true (agent consent endpoints), the exception is built from a strict
   * sanitized copy where any string containing a secret becomes {@code [redacted]} as a whole and
   * any non-JSON or empty body becomes {@code [redacted]}.
   */
  private CompletableFuture<TransportResponse> send(
      String method,
      URI uri,
      Map<String, String> extraHeaders,
      byte[] body,
      List<String> extraSecrets,
      boolean strictConsent,
      boolean sanitizeTransport) {
    Map<String, List<String>> headers = new LinkedHashMap<>();
    headers.put("Accept", List.of("application/json"));
    headers.put("User-Agent", List.of(userAgent()));
    headers.put("X-Didit-Client", List.of("java/" + Version.VERSION));
    extraHeaders.forEach((k, v) -> headers.put(k, List.of(v)));
    List<String> effectiveSecrets = collectEffectiveSecrets(extraSecrets, extraHeaders);
    String rawPath = uri.getRawPath();
    String path = redactPath(rawPath == null ? "" : rawPath, effectiveSecrets);
    String where = method + " " + path;
    me.didit.core.TransportRequest request =
        me.didit.core.TransportRequest.of(method, uri, headers, body, timeout);
    CompletableFuture<TransportResponse> sent;
    try {
      sent = transport.send(request);
    } catch (RuntimeException e) {
      sent = CompletableFuture.failedFuture(e);
    }
    return sent.orTimeout(timeout.toMillis() + 50, TimeUnit.MILLISECONDS)
        .handle(
            (response, error) -> {
              if (error != null) {
                throw new CompletionException(
                    connectionError(
                        where, error, effectiveSecrets, strictConsent, sanitizeTransport));
              }
              int status = response.statusCode();
              if (status >= 200 && status < 300) {
                // A successful response reaches the caller unchanged.
                return response;
              }
              throw new CompletionException(
                  statusError(response, status, where, effectiveSecrets, strictConsent));
            });
  }

  private static ApiStatusException statusError(
      TransportResponse response,
      int status,
      String where,
      List<String> secrets,
      boolean strictConsent) {
    if (strictConsent) {
      // Every error of a consent call is built from a sanitized copy only.
      TransportResponse answer = sanitized(response, secrets);
      byte[] bytes;
      try (TransportResponse r = answer) {
        bytes = r.body().readAllBytes();
      } catch (IOException | RuntimeException e) {
        bytes = new byte[0];
      }
      JsonNode parsed = null;
      if (bytes.length > 0) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        try {
          parsed = Json.parse(text);
        } catch (UnexpectedResponseException e) {
          parsed = Json.nodes().textNode(text);
        }
      }
      return ApiStatusException.create(status, oauthDetail(parsed), answer.headers(), where);
    }
    byte[] bytes;
    try (TransportResponse r = response) {
      bytes = r.body().readAllBytes();
    } catch (IOException | RuntimeException e) {
      bytes = new byte[0];
    }
    JsonNode parsed = null;
    if (bytes.length > 0) {
      if (secrets.isEmpty()) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        try {
          parsed = Json.parse(text);
        } catch (UnexpectedResponseException e) {
          parsed = Json.nodes().textNode(text);
        }
      } else {
        try {
          JsonNode node = Json.parseStrict(bytes);
          parsed =
              node.isMissingNode()
                  ? Json.nodes()
                      .textNode(
                          redactStatusText(new String(bytes, StandardCharsets.UTF_8), secrets))
                  : redactStatusJson(node, secrets);
        } catch (UnexpectedResponseException | StackOverflowError e) {
          parsed =
              Json.nodes()
                  .textNode(redactStatusText(new String(bytes, StandardCharsets.UTF_8), secrets));
        }
      }
    }
    Headers cleanHeaders =
        secrets.isEmpty() ? response.headers() : sanitizeStatusHeaders(response.headers(), secrets);
    return ApiStatusException.create(status, oauthDetail(parsed), cleanHeaders, where);
  }

  /**
   * Header names are case-insensitive: compare the case-folded name with each case-folded secret.
   */
  private static boolean nameHasSecret(String name, List<String> secrets) {
    String folded = name.toLowerCase(java.util.Locale.ROOT);
    for (String secret : secrets) {
      if (secret != null
          && !secret.isEmpty()
          && folded.contains(secret.toLowerCase(java.util.Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  /**
   * The whole response of a call whose answer may echo secrets, sanitized to build an error: the
   * status kept, each header whose name contains a secret dropped, the other values redacted, and
   * the body redacted structurally ({@code [redacted]} when it is not JSON, has trailing content or
   * is empty).
   */
  private static TransportResponse sanitized(TransportResponse response, List<String> secrets) {
    byte[] bytes;
    try (TransportResponse r = response) {
      bytes = r.body().readAllBytes();
    } catch (IOException | RuntimeException e) {
      // A body that fails mid-read is a connection error with a fixed message and no cause.
      throw new CompletionException(consentReadFailure());
    }
    String body = REDACTED;
    if (bytes.length > 0) {
      try {
        JsonNode parsed = Json.parseStrict(bytes);
        if (!parsed.isMissingNode()) {
          body = Json.write(redactNode(parsed, secrets));
        }
      } catch (UnexpectedResponseException | StackOverflowError e) {
        // Not JSON, or nested past the parser's depth limit or the walk's stack: not JSON.
        body = REDACTED;
      }
    }
    return new TransportResponse(
        response.statusCode(),
        sanitizeHeaders(response.headers(), secrets),
        body.getBytes(StandardCharsets.UTF_8));
  }

  private static Headers sanitizeHeaders(Headers headers, List<String> secrets) {
    Map<String, List<String>> cleanHeaders = new LinkedHashMap<>();
    headers
        .map()
        .forEach(
            (name, values) -> {
              if (!nameHasSecret(name, secrets)) {
                List<String> clean = new java.util.ArrayList<>();
                values.forEach(value -> clean.add(redact(value, secrets)));
                cleanHeaders.put(name, clean);
              }
            });
    return Headers.of(cleanHeaders);
  }

  private static final String REDACTED = "[redacted]";

  /**
   * Strings shorter than this are not secrets: field names such as {@code id} and values such as
   * {@code public-key} would otherwise erase error codes like {@code invalid_grant}.
   */
  // Sensitive values are 16+ chars: user handles are 16-byte ids (22 base64url), credential ids 16+
  // bytes.
  private static final int MIN_SECRET_LENGTH = 16;

  /**
   * Every string of at least 16 characters inside {@code node}, object keys and values, at any
   * depth.
   */
  private static void collectStrings(JsonNode node, List<String> out) {
    if (node.isTextual()) {
      if (node.asText().length() >= MIN_SECRET_LENGTH) {
        out.add(node.asText());
      }
    } else if (node.isObject()) {
      node.properties()
          .forEach(
              field -> {
                collectStrings(Json.nodes().textNode(field.getKey()), out);
                collectStrings(field.getValue(), out);
              });
    } else if (node.isContainerNode()) {
      node.forEach(child -> collectStrings(child, out));
    }
  }

  /** {@code text}, or {@code [redacted]} as a whole when it contains a secret anywhere. */
  private static String redact(String text, List<String> secrets) {
    for (String secret : secrets) {
      if (secret != null && !secret.isEmpty() && text.contains(secret)) {
        return REDACTED;
      }
    }
    return text;
  }

  private static JsonNode redactNode(JsonNode node, List<String> secrets) {
    if (node.isTextual()) {
      return Json.nodes().textNode(redact(node.asText(), secrets));
    }
    if (node.isObject()) {
      ObjectNode out = Json.nodes().objectNode();
      // Reserve every safe key name first, so a placeholder never takes one.
      java.util.Set<String> taken = new java.util.HashSet<>();
      node.fieldNames()
          .forEachRemaining(
              name -> {
                if (redact(name, secrets).equals(name)) {
                  taken.add(name);
                }
              });
      int[] next = {1};
      node.fieldNames()
          .forEachRemaining(
              name -> {
                String shown = name;
                if (!redact(name, secrets).equals(name)) {
                  do {
                    shown = next[0] == 1 ? REDACTED : REDACTED + next[0];
                    next[0]++;
                  } while (taken.contains(shown));
                  taken.add(shown);
                }
                out.set(shown, redactNode(node.get(name), secrets));
              });
      return out;
    }
    if (node.isArray()) {
      com.fasterxml.jackson.databind.node.ArrayNode out = Json.nodes().arrayNode();
      node.forEach(child -> out.add(redactNode(child, secrets)));
      return out;
    }
    return node;
  }

  /**
   * Runs {@code parse}; a malformed answer is rethrown with a fixed message and without the
   * parser's cause, which quotes the source text.
   */
  private static <T> T redactingUnexpected(java.util.function.Supplier<T> parse) {
    try {
      return parse.get();
    } catch (UnexpectedResponseException e) {
      // Never parser text: Jackson can quote a fragment of an unquoted secret token.
      throw new UnexpectedResponseException("Malformed response from the agent consent endpoint");
    } catch (ApiConnectionException e) {
      // The body failed mid-read: the underlying message and cause are never kept.
      throw consentReadFailure();
    }
  }

  private static ApiConnectionException consentReadFailure() {
    return new ApiConnectionException(
        "Connection error while reading the agent consent response", null);
  }

  /** Puts {@code error: error_description} first so the exception message names the error. */
  private static @Nullable JsonNode oauthDetail(@Nullable JsonNode body) {
    if (body == null || !body.isObject() || !body.path("error").isTextual() || body.has("detail")) {
      return body;
    }
    ObjectNode copy = ((ObjectNode) body).deepCopy();
    String error = body.path("error").asText();
    String description = body.path("error_description").asText("");
    copy.put("detail", description.isEmpty() ? error : error + ": " + description);
    return copy;
  }

  private static Throwable unwrap(Throwable error) {
    Throwable cause = error;
    while ((cause instanceof CompletionException || cause instanceof ExecutionException)
        && cause.getCause() != null) {
      cause = cause.getCause();
    }
    return cause;
  }

  /** The exception a failed future stands for. */
  private static RuntimeException failure(Throwable error) {
    Throwable cause = unwrap(error);
    return cause instanceof RuntimeException
        ? (RuntimeException) cause
        : new DiditException("Authentication call failed", cause);
  }

  private static List<String> collectEffectiveSecrets(
      List<String> extraSecrets, Map<String, String> extraHeaders) {
    Set<String> out = new LinkedHashSet<>(extraSecrets.size() + 2);
    for (String secret : extraSecrets) {
      addSecret(out, secret);
    }
    collectBearerSecrets(out, extraHeaders);
    return out.isEmpty() ? List.of() : List.copyOf(out);
  }

  private static void addSecret(Set<String> out, @Nullable String value) {
    if (value == null) {
      return;
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      return;
    }
    out.add(value);
    out.add(trimmed);
  }

  private static void collectBearerSecrets(Set<String> out, Map<String, String> extraHeaders) {
    for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
      if (entry.getKey().equalsIgnoreCase("Authorization")) {
        String raw = entry.getValue();
        int start = 0;
        while (start < raw.length() && raw.charAt(start) <= ' ') {
          start++;
        }
        if (raw.regionMatches(true, start, "Bearer", 0, 6)
            && start + 6 < raw.length()
            && (raw.charAt(start + 6) == ' ' || raw.charAt(start + 6) == '\t')) {
          addSecret(out, raw.substring(start + 7));
        }
      }
    }
  }

  private static final int MIN_UNBOUNDED_SECRET_LENGTH = 4;
  private static final int MIN_FRAGMENT_NEEDLE_LENGTH = 8;
  private static final int MIN_EOF_FRAGMENT_LENGTH = 6;
  private static final int MIN_INTERIOR_FRAGMENT_FLOOR = 7;
  private static final int MAX_INTERIOR_FRAGMENT_THRESHOLD = 12;
  private static final char[] HEX_UPPER = "0123456789ABCDEF".toCharArray();

  private static int interiorFragmentThreshold(int needleLen) {
    return Math.min(
        MAX_INTERIOR_FRAGMENT_THRESHOLD, Math.max(MIN_INTERIOR_FRAGMENT_FLOOR, needleLen / 2));
  }

  private static List<String> secretSpellings(List<String> secrets) {
    Set<String> out = new LinkedHashSet<>(secrets.size() * 2);
    for (String secret : secrets) {
      if (secret.isEmpty()) {
        continue;
      }
      out.add(secret);
      String jsonEscaped = Json.write(Json.nodes().textNode(secret));
      if (jsonEscaped.length() >= 2) {
        String inner = jsonEscaped.substring(1, jsonEscaped.length() - 1);
        if (!inner.isEmpty()) {
          out.add(inner);
          if (inner.indexOf('/') >= 0) {
            out.add(inner.replace("/", "\\/"));
          }
        }
      }
      String rfc3986 = encodePercent(secret);
      if (!rfc3986.isEmpty()) {
        out.add(rfc3986);
        out.add(lowercasePercentHex(rfc3986));
      }
      String formEncoded = URLEncoder.encode(secret, StandardCharsets.UTF_8);
      if (!formEncoded.isEmpty()) {
        out.add(formEncoded);
        out.add(lowercasePercentHex(formEncoded));
        if (formEncoded.indexOf('+') >= 0) {
          String pctSpace = formEncoded.replace("+", "%20");
          out.add(pctSpace);
          out.add(lowercasePercentHex(pctSpace));
        }
      }
    }
    return new ArrayList<>(out);
  }

  private static boolean isUnreserved(int c) {
    return (c >= 'a' && c <= 'z')
        || (c >= 'A' && c <= 'Z')
        || (c >= '0' && c <= '9')
        || c == '-'
        || c == '.'
        || c == '_'
        || c == '~';
  }

  private static String encodePercent(String value) {
    boolean allUnreserved = true;
    for (int i = 0; i < value.length(); i++) {
      if (!isUnreserved(value.charAt(i))) {
        allUnreserved = false;
        break;
      }
    }
    if (allUnreserved) {
      return value;
    }
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    StringBuilder out = new StringBuilder(bytes.length + 12);
    for (byte b : bytes) {
      int c = b & 0xff;
      if (isUnreserved(c)) {
        out.append((char) c);
      } else {
        out.append('%').append(HEX_UPPER[(c >>> 4) & 0x0f]).append(HEX_UPPER[c & 0x0f]);
      }
    }
    return out.toString();
  }

  private static String lowercasePercentHex(String encoded) {
    if (encoded.indexOf('%') < 0) {
      return encoded;
    }
    int len = encoded.length();
    StringBuilder out = new StringBuilder(len);
    for (int i = 0; i < len; i++) {
      char c = encoded.charAt(i);
      if (c == '%'
          && i + 2 < len
          && hexDigit(encoded.charAt(i + 1)) >= 0
          && hexDigit(encoded.charAt(i + 2)) >= 0) {
        out.append('%')
            .append(Character.toLowerCase(encoded.charAt(i + 1)))
            .append(Character.toLowerCase(encoded.charAt(i + 2)));
        i += 2;
      } else {
        out.append(c);
      }
    }
    return out.toString();
  }

  private static final class DecodedPath {
    final String text;
    final int[] rawStart;
    final int[] rawEnd;

    DecodedPath(String text, int[] rawStart, int[] rawEnd) {
      this.text = text;
      this.rawStart = rawStart;
      this.rawEnd = rawEnd;
    }
  }

  private static String redactPath(String rawPath, List<String> secrets) {
    if (rawPath.isEmpty() || secrets.isEmpty()) {
      return rawPath;
    }
    List<String> needles = secretSpellings(secrets);
    String[] segments = rawPath.split("/", -1);
    boolean segmentChanged = false;
    for (int i = 0; i < segments.length; i++) {
      String seg = segments[i];
      if (!seg.isEmpty() && pathPartHasSecret(seg, needles)) {
        segments[i] = REDACTED;
        segmentChanged = true;
      }
    }
    String result = segmentChanged ? String.join("/", segments) : rawPath;
    if (pathPartHasSecret(result, needles)) {
      return redactPathSpans(result, needles);
    }
    return result;
  }

  private static boolean pathPartHasSecret(String part, List<String> needles) {
    if (hasStatusSecret(part, needles, false)) {
      return true;
    }
    if (part.indexOf('%') >= 0) {
      String decoded = decodePercent(part).text;
      if (!decoded.equals(part)) {
        if (hasStatusSecret(decoded, needles, false)) {
          return true;
        }
        if (decoded.indexOf('%') >= 0) {
          String doubleDecoded = decodePercent(decoded).text;
          if (!doubleDecoded.equals(decoded) && hasStatusSecret(doubleDecoded, needles, false)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static String redactPathSpans(String rawPath, List<String> needles) {
    @Nullable List<int[]> spans = findStatusSpans(rawPath, needles, false);
    if (rawPath.indexOf('%') >= 0) {
      DecodedPath decoded = decodePercent(rawPath);
      @Nullable List<int[]> decodedSpans = findStatusSpans(decoded.text, needles, false);
      if (decodedSpans != null) {
        if (spans == null) {
          spans = new ArrayList<>(decodedSpans.size());
        }
        for (int[] span : decodedSpans) {
          spans.add(new int[] {decoded.rawStart[span[0]], decoded.rawEnd[span[1] - 1]});
        }
      }
    }
    return applySpans(rawPath, spans);
  }

  private static DecodedPath decodePercent(String rawPath) {
    int len = rawPath.length();
    StringBuilder out = new StringBuilder(len);
    int[] rawStart = new int[len];
    int[] rawEnd = new int[len];
    int outLen = 0;
    byte[] utf8 = null;
    int i = 0;
    while (i < len) {
      int b = percentByte(rawPath, i);
      if (b < 0) {
        out.append(rawPath.charAt(i));
        rawStart[outLen] = i;
        rawEnd[outLen] = i + 1;
        outLen++;
        i++;
      } else if (b < 0x80) {
        out.append((char) b);
        rawStart[outLen] = i;
        rawEnd[outLen] = i + 3;
        outLen++;
        i += 3;
      } else {
        int runStart = i;
        int n = 0;
        if (utf8 == null) {
          utf8 = new byte[Math.min(len / 3 + 1, 64)];
        }
        while (i < len) {
          int next = percentByte(rawPath, i);
          if (next < 0x80) {
            break;
          }
          if (n == utf8.length) {
            utf8 = Arrays.copyOf(utf8, utf8.length * 2);
          }
          utf8[n++] = (byte) next;
          i += 3;
        }
        String chunk = new String(utf8, 0, n, StandardCharsets.UTF_8);
        for (int k = 0; k < chunk.length(); k++) {
          out.append(chunk.charAt(k));
          rawStart[outLen] = runStart;
          rawEnd[outLen] = i;
          outLen++;
        }
      }
    }
    return new DecodedPath(out.toString(), rawStart, rawEnd);
  }

  private static int percentByte(String s, int index) {
    if (index + 2 >= s.length() || s.charAt(index) != '%') {
      return -1;
    }
    int hi = hexDigit(s.charAt(index + 1));
    int lo = hexDigit(s.charAt(index + 2));
    return hi < 0 || lo < 0 ? -1 : (hi << 4) | lo;
  }

  private static int hexDigit(char c) {
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    if (c >= 'A' && c <= 'F') {
      return c - 'A' + 10;
    }
    return -1;
  }

  private static String redactStatusText(String text, List<String> secrets) {
    if (text.isEmpty() || secrets.isEmpty()) {
      return text;
    }
    return redactStatusSpans(text, secretSpellings(secrets), false);
  }

  private static JsonNode redactStatusJson(JsonNode node, List<String> secrets) {
    if (secrets.isEmpty()) {
      return node;
    }
    List<String> needles = secretSpellings(secrets);
    if (!containsStatusSecret(node, needles)) {
      return node;
    }
    return redactStatusJsonCopy(node, needles);
  }

  private static boolean containsStatusSecret(JsonNode node, List<String> needles) {
    if (node.isTextual()) {
      return hasStatusSecret(node.asText(), needles, false);
    }
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        if (hasStatusSecret(entry.getKey(), needles, false)
            || containsStatusSecret(entry.getValue(), needles)) {
          return true;
        }
      }
      return false;
    }
    if (node.isArray()) {
      for (JsonNode child : node) {
        if (containsStatusSecret(child, needles)) {
          return true;
        }
      }
    }
    return false;
  }

  private static JsonNode redactStatusJsonCopy(JsonNode node, List<String> needles) {
    if (node.isTextual()) {
      return Json.nodes().textNode(redactStatusSpans(node.asText(), needles, false));
    }
    if (node.isObject()) {
      ObjectNode out = Json.nodes().objectNode();
      Set<String> taken = new HashSet<>();
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        String key = entry.getKey();
        if (!hasStatusSecret(key, needles, false)) {
          taken.add(key);
        }
      }
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        String key = entry.getKey();
        String shown = key;
        if (hasStatusSecret(key, needles, false)) {
          String base = redactStatusSpans(key, needles, false);
          shown = base;
          int suffix = 2;
          while (taken.contains(shown)) {
            shown = base + suffix;
            suffix++;
          }
          taken.add(shown);
        }
        out.set(shown, redactStatusJsonCopy(entry.getValue(), needles));
      }
      return out;
    }
    if (node.isArray()) {
      ArrayNode out = Json.nodes().arrayNode();
      for (JsonNode child : node) {
        out.add(redactStatusJsonCopy(child, needles));
      }
      return out;
    }
    return node;
  }

  private static Headers sanitizeStatusHeaders(Headers headers, List<String> secrets) {
    if (secrets.isEmpty()) {
      return headers;
    }
    List<String> needles = secretSpellings(secrets);
    boolean needsRedaction = false;
    for (Map.Entry<String, List<String>> entry : headers.map().entrySet()) {
      if (hasStatusSecret(entry.getKey(), needles, true)) {
        needsRedaction = true;
        break;
      }
      for (String value : entry.getValue()) {
        if (hasStatusSecret(value, needles, false)) {
          needsRedaction = true;
          break;
        }
      }
      if (needsRedaction) {
        break;
      }
    }
    if (!needsRedaction) {
      return headers;
    }
    Map<String, List<String>> cleanHeaders = new LinkedHashMap<>();
    headers
        .map()
        .forEach(
            (name, values) -> {
              if (!hasStatusSecret(name, needles, true)) {
                List<String> clean = new ArrayList<>(values.size());
                for (String value : values) {
                  clean.add(redactStatusSpans(value, needles, false));
                }
                cleanHeaders.put(name, clean);
              }
            });
    return Headers.of(cleanHeaders);
  }

  private static String redactStatusSpans(String text, List<String> needles, boolean ignoreCase) {
    return applySpans(text, findStatusSpans(text, needles, ignoreCase));
  }

  private static boolean hasStatusSecret(String text, List<String> needles, boolean ignoreCase) {
    int textLen = text.length();
    if (textLen == 0 || needles.isEmpty()) {
      return false;
    }
    int effectiveEnd = textLen;
    while (effectiveEnd > 0 && text.charAt(effectiveEnd - 1) == '\uFFFD') {
      effectiveEnd--;
    }
    for (String needle : needles) {
      int needleLen = needle.length();
      if (needleLen == 0) {
        continue;
      }
      if (needleLen <= textLen) {
        int idx = indexOf(text, needle, 0, ignoreCase);
        while (idx >= 0) {
          if (matchesBoundary(text, idx, idx + needleLen, needle)) {
            return true;
          }
          idx = indexOf(text, needle, idx + 1, ignoreCase);
        }
      }
      if (needleLen >= MIN_FRAGMENT_NEEDLE_LENGTH) {
        int minInterior = interiorFragmentThreshold(needleLen);
        if (minInterior < needleLen && minInterior <= textLen) {
          if (indexOf(text, needle.substring(0, minInterior), 0, ignoreCase) >= 0
              || indexOf(text, needle.substring(needleLen - minInterior), 0, ignoreCase) >= 0) {
            return true;
          }
        }
        int maxEof = Math.min(needleLen - 1, effectiveEnd);
        for (int len = maxEof; len >= MIN_EOF_FRAGMENT_LENGTH; len--) {
          if (text.regionMatches(ignoreCase, effectiveEnd - len, needle, 0, len)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static @Nullable List<int[]> findStatusSpans(
      String text, List<String> needles, boolean ignoreCase) {
    int textLen = text.length();
    if (textLen == 0 || needles.isEmpty()) {
      return null;
    }
    int effectiveEnd = textLen;
    while (effectiveEnd > 0 && text.charAt(effectiveEnd - 1) == '\uFFFD') {
      effectiveEnd--;
    }
    List<int[]> spans = null;
    for (String needle : needles) {
      int needleLen = needle.length();
      if (needleLen == 0) {
        continue;
      }
      if (needleLen <= textLen) {
        int idx = indexOf(text, needle, 0, ignoreCase);
        while (idx >= 0) {
          if (matchesBoundary(text, idx, idx + needleLen, needle)) {
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {idx, idx + needleLen});
          }
          idx = indexOf(text, needle, idx + 1, ignoreCase);
        }
      }
      if (needleLen >= MIN_FRAGMENT_NEEDLE_LENGTH) {
        int minInterior = interiorFragmentThreshold(needleLen);
        if (minInterior < needleLen && minInterior <= textLen) {
          String prefixSeed = needle.substring(0, minInterior);
          int idx = indexOf(text, prefixSeed, 0, ignoreCase);
          while (idx >= 0) {
            int matched = minInterior;
            while (matched < needleLen
                && idx + matched < textLen
                && charsMatch(text.charAt(idx + matched), needle.charAt(matched), ignoreCase)) {
              matched++;
            }
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {idx, idx + matched});
            idx = indexOf(text, prefixSeed, idx + 1, ignoreCase);
          }
          String suffixSeed = needle.substring(needleLen - minInterior);
          idx = indexOf(text, suffixSeed, 0, ignoreCase);
          while (idx >= 0) {
            int end = idx + minInterior;
            int start = idx;
            int matched = minInterior;
            while (matched < needleLen
                && start > 0
                && charsMatch(
                    text.charAt(start - 1), needle.charAt(needleLen - 1 - matched), ignoreCase)) {
              start--;
              matched++;
            }
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {start, end});
            idx = indexOf(text, suffixSeed, idx + 1, ignoreCase);
          }
        }
        int maxEof = Math.min(needleLen - 1, effectiveEnd);
        for (int len = maxEof; len >= MIN_EOF_FRAGMENT_LENGTH; len--) {
          int start = effectiveEnd - len;
          if (text.regionMatches(ignoreCase, start, needle, 0, len)) {
            if (spans == null) {
              spans = new ArrayList<>();
            }
            spans.add(new int[] {start, textLen});
            break;
          }
        }
      }
    }
    return spans;
  }

  private static String applySpans(String text, @Nullable List<int[]> spans) {
    if (spans == null || spans.isEmpty()) {
      return text;
    }
    int textLen = text.length();
    spans.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(b[1], a[1]));
    StringBuilder out = new StringBuilder(textLen);
    int pos = 0;
    int curStart = spans.get(0)[0];
    int curEnd = spans.get(0)[1];
    for (int i = 1; i < spans.size(); i++) {
      int[] next = spans.get(i);
      if (next[0] <= curEnd) {
        if (next[1] > curEnd) {
          curEnd = next[1];
        }
      } else {
        out.append(text, pos, curStart).append(REDACTED);
        pos = curEnd;
        curStart = next[0];
        curEnd = next[1];
      }
    }
    out.append(text, pos, curStart).append(REDACTED);
    out.append(text, curEnd, textLen);
    return out.toString();
  }

  private static boolean isWordChar(char c) {
    return (c >= 'a' && c <= 'z')
        || (c >= 'A' && c <= 'Z')
        || (c >= '0' && c <= '9')
        || c == '_';
  }

  private static boolean matchesBoundary(String text, int start, int end, String needle) {
    if (needle.length() >= MIN_UNBOUNDED_SECRET_LENGTH) {
      return true;
    }
    if (start > 0 && isWordChar(needle.charAt(0)) && isWordChar(text.charAt(start - 1))) {
      return false;
    }
    if (end < text.length()
        && isWordChar(needle.charAt(needle.length() - 1))
        && isWordChar(text.charAt(end))) {
      return false;
    }
    return true;
  }

  private static boolean charsMatch(char a, char b, boolean ignoreCase) {
    if (a == b) {
      return true;
    }
    if (!ignoreCase) {
      return false;
    }
    return Character.toLowerCase(a) == Character.toLowerCase(b)
        || Character.toUpperCase(a) == Character.toUpperCase(b);
  }

  private static int indexOf(String text, String needle, int fromIndex, boolean ignoreCase) {
    if (!ignoreCase) {
      return text.indexOf(needle, fromIndex);
    }
    int max = text.length() - needle.length();
    for (int i = fromIndex; i <= max; i++) {
      if (text.regionMatches(true, i, needle, 0, needle.length())) {
        return i;
      }
    }
    return -1;
  }

  private static IOException sanitizedTransportCause() {
    return new IOException("transport failure (details withheld)");
  }

  private static void closeQuietly(TransportResponse response) {
    try {
      response.close();
    } catch (RuntimeException e) {
      // Nothing useful to do: the response is being discarded.
    }
  }

  private static DiditException connectionError(
      String where,
      Throwable error,
      List<String> secrets,
      boolean strictConsent,
      boolean sanitizeTransport) {
    Throwable cause = unwrap(error);
    if (!sanitizeTransport) {
      if (cause instanceof DiditException) {
        return (DiditException) cause;
      }
      if (cause instanceof TimeoutException
          || cause instanceof java.net.http.HttpTimeoutException) {
        return new ApiTimeoutException("Request timed out: " + where, cause);
      }
      return new ApiConnectionException("Connection error on " + where, cause);
    }
    if (cause instanceof ApiStatusException) {
      ApiStatusException statusEx = (ApiStatusException) cause;
      JsonNode cleanBody;
      Headers cleanHeaders;
      if (strictConsent) {
        cleanBody =
            statusEx
                .body()
                .map(
                    body -> {
                      if (body.isTextual()) {
                        return (JsonNode) Json.nodes().textNode(REDACTED);
                      }
                      try {
                        return oauthDetail(redactNode(body, secrets));
                      } catch (StackOverflowError e) {
                        return Json.nodes().textNode(REDACTED);
                      }
                    })
                .orElse(null);
        cleanHeaders = sanitizeHeaders(statusEx.headers(), secrets);
      } else if (!secrets.isEmpty()) {
        cleanBody =
            statusEx
                .body()
                .map(
                    body -> {
                      try {
                        return oauthDetail(redactStatusJson(body, secrets));
                      } catch (StackOverflowError e) {
                        return Json.nodes().textNode(REDACTED);
                      }
                    })
                .orElse(null);
        cleanHeaders = sanitizeStatusHeaders(statusEx.headers(), secrets);
      } else {
        cleanBody = statusEx.body().map(Authentication::oauthDetail).orElse(null);
        cleanHeaders = statusEx.headers();
      }
      return ApiStatusException.create(statusEx.statusCode(), cleanBody, cleanHeaders, where);
    }
    if (cause instanceof UnexpectedResponseException) {
      return new UnexpectedResponseException("Invalid response from " + where);
    }
    // A transport error may quote the serialized request in a spelling no match finds: keep the
    // error type and a fixed cause, none of the underlying text.
    boolean timedOut =
        cause instanceof TimeoutException
            || cause instanceof java.net.http.HttpTimeoutException
            || cause instanceof ApiTimeoutException;
    return timedOut
        ? new ApiTimeoutException("Request timed out: " + where, sanitizedTransportCause())
        : new ApiConnectionException("Connection error on " + where, sanitizedTransportCause());
  }

  private static ObjectNode jsonObject(TransportResponse response, String what) {
    return jsonObject(response, what, false, false);
  }

  private static ObjectNode jsonObject(
      TransportResponse response, String what, boolean strict, boolean sanitizeTransport) {
    byte[] bytes;
    try (TransportResponse r = response) {
      bytes = r.body().readAllBytes();
    } catch (IOException | RuntimeException e) {
      throw new ApiConnectionException(
          "Failed to read " + what, sanitizeTransport ? sanitizedTransportCause() : e);
    }
    JsonNode node;
    try {
      node = strict ? Json.parseStrict(bytes) : Json.parse(bytes);
    } catch (UnexpectedResponseException e) {
      if (sanitizeTransport) {
        throw new UnexpectedResponseException("Invalid JSON in " + what);
      }
      throw e;
    }
    if (!node.isObject()) {
      throw new UnexpectedResponseException(
          "The issuer returned " + what + " that is not a JSON object");
    }
    return (ObjectNode) node;
  }

  private static final String USER_AGENT =
      "didit-java/"
          + Version.VERSION
          + " (Java "
          + System.getProperty("java.version", "unknown")
          + "; "
          + System.getProperty("os.name", "unknown")
          + ")";

  private static final ProxySelector UNAVAILABLE_PROXY =
      new ProxySelector() {
        @Override
        public List<Proxy> select(URI uri) {
          return List.of(Proxy.NO_PROXY);
        }

        @Override
        public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {}
      };

  private static volatile @Nullable SharedTransport defaultTransport;

  @FunctionalInterface
  interface ProxySelectorLookup {
    @Nullable ProxySelector get();
  }

  private static JdkHttpTransport sharedDefaultTransport() {
    return sharedDefaultTransport(ProxySelector::getDefault);
  }

  @SuppressWarnings("ReferenceEquality")
  static JdkHttpTransport sharedDefaultTransport(ProxySelectorLookup proxyLookup) {
    SSLContext ssl = currentDefaultSslContext();
    if (ssl == null) {
      return JdkHttpTransport.create(DEFAULT_TIMEOUT);
    }
    ProxySelector proxy = currentDefaultProxySelector(proxyLookup);
    if (proxy == UNAVAILABLE_PROXY) {
      return JdkHttpTransport.create(DEFAULT_TIMEOUT);
    }
    SharedTransport cached = defaultTransport;
    if (cached != null && cached.matches(ssl, proxy)) {
      return cached.transport;
    }
    synchronized (Authentication.class) {
      ssl = currentDefaultSslContext();
      if (ssl == null) {
        return JdkHttpTransport.create(DEFAULT_TIMEOUT);
      }
      proxy = currentDefaultProxySelector(proxyLookup);
      if (proxy == UNAVAILABLE_PROXY) {
        return JdkHttpTransport.create(DEFAULT_TIMEOUT);
      }
      cached = defaultTransport;
      if (cached != null && cached.matches(ssl, proxy)) {
        return cached.transport;
      }
      JdkHttpTransport created =
          new JdkHttpTransport(
              HttpClient.newBuilder()
                  .connectTimeout(DEFAULT_TIMEOUT)
                  .followRedirects(HttpClient.Redirect.NEVER)
                  .sslContext(ssl)
                  .proxy(proxy == null ? HttpClient.Builder.NO_PROXY : proxy)
                  .build());
      defaultTransport = new SharedTransport(created, ssl, proxy);
      return created;
    }
  }

  private static @Nullable SSLContext currentDefaultSslContext() {
    try {
      return SSLContext.getDefault();
    } catch (NoSuchAlgorithmException | SecurityException e) {
      return null;
    }
  }

  private static @Nullable ProxySelector currentDefaultProxySelector(
      ProxySelectorLookup proxyLookup) {
    try {
      return proxyLookup.get();
    } catch (SecurityException e) {
      return UNAVAILABLE_PROXY;
    }
  }

  /**
   * Shared thread-safe default transport, reused only while the JVM default {@link SSLContext} and
   * {@link ProxySelector} are unchanged.
   */
  private static final class SharedTransport {
    final JdkHttpTransport transport;
    final SSLContext sslContext;
    final @Nullable ProxySelector proxySelector;

    SharedTransport(
        JdkHttpTransport transport, SSLContext sslContext, @Nullable ProxySelector proxySelector) {
      this.transport = transport;
      this.sslContext = sslContext;
      this.proxySelector = proxySelector;
    }

    @SuppressWarnings("ReferenceEquality")
    boolean matches(SSLContext currentSsl, @Nullable ProxySelector currentProxy) {
      return sslContext == currentSsl && proxySelector == currentProxy;
    }
  }

  private static String userAgent() {
    return USER_AGENT;
  }

  private static <T> T await(CompletableFuture<T> future) {
    try {
      return future.get();
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new ApiConnectionException("Interrupted while waiting for the issuer", e);
    } catch (ExecutionException e) {
      throw failure(e);
    }
  }

  @Override
  public String toString() {
    return "Authentication{issuer=" + issuer + "}";
  }

  /** Builds an {@link Authentication}. */
  public static final class Builder {
    private @Nullable String issuer;
    private @Nullable String clientId;
    private Duration leeway = DEFAULT_LEEWAY;
    private Duration timeout = DEFAULT_TIMEOUT;
    private @Nullable HttpTransport transport;
    private @Nullable HttpClient httpClient;
    private Clock clock = Clock.systemUTC();

    private Builder() {}

    /**
     * The issuer: {@code https://<slug>.auth.didit.me} or your custom domain.
     *
     * @param issuer the issuer URL
     * @return this builder
     */
    public Builder issuer(String issuer) {
      this.issuer = Objects.requireNonNull(issuer, "issuer");
      return this;
    }

    /**
     * The issuer named by a publishable key.
     *
     * @param publishableKey {@code pk_live_...} or {@code pk_test_...}
     * @return this builder
     */
    public Builder publishableKey(String publishableKey) {
      this.issuer = PublishableKey.parse(publishableKey).issuer();
      return this;
    }

    /**
     * Your application id: sent with token requests and used as the default audience.
     *
     * @param clientId the application id
     * @return this builder
     */
    public Builder clientId(String clientId) {
      if (clientId.isEmpty()) {
        throw new ConfigurationException("clientId must not be empty");
      }
      this.clientId = clientId;
      return this;
    }

    /**
     * The clock tolerance for {@code exp}, {@code nbf} and {@code iat}. Defaults to 60 seconds.
     *
     * @param leeway zero or more
     * @return this builder
     */
    public Builder leeway(Duration leeway) {
      if (leeway.isNegative()) {
        throw new ConfigurationException("leeway must not be negative");
      }
      this.leeway = leeway;
      return this;
    }

    /**
     * The timeout of each call to the issuer. Defaults to 10 seconds. Calls are never retried.
     *
     * @param timeout a positive duration
     * @return this builder
     */
    public Builder timeout(Duration timeout) {
      if (timeout.isNegative() || timeout.isZero()) {
        throw new ConfigurationException("timeout must be positive");
      }
      this.timeout = timeout;
      return this;
    }

    /**
     * Sends requests with this {@link HttpClient}; it must not follow redirects.
     *
     * @param httpClient the client
     * @return this builder
     */
    public Builder httpClient(HttpClient httpClient) {
      this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
      return this;
    }

    /**
     * Sends requests through a custom transport, for example a stubbed issuer in tests.
     *
     * @param transport the transport
     * @return this builder
     */
    public Builder transport(HttpTransport transport) {
      this.transport = Objects.requireNonNull(transport, "transport");
      return this;
    }

    /**
     * The clock that gives "now", for tests.
     *
     * @param clock the clock
     * @return this builder
     */
    public Builder clock(Clock clock) {
      this.clock = Objects.requireNonNull(clock, "clock");
      return this;
    }

    /**
     * Builds the client.
     *
     * @return the client
     * @throws ConfigurationException when no valid issuer is set
     */
    public Authentication build() {
      if (issuer == null) {
        throw new ConfigurationException("Set the issuer or a publishable key");
      }
      return new Authentication(this, Issuers.normalize(issuer));
    }
  }
}
