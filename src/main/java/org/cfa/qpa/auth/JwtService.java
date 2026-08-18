package org.cfa.qpa.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues and validates the bearer access tokens used on every protected endpoint.
 *
 * <p><b>Signing key.</b> Taken from configuration, which in every deployed environment
 * means an injected secret. When none is configured a random key is generated at
 * startup: that keeps a developer's first run working without putting a usable
 * signing secret in the repository, and it deliberately invalidates all tokens on
 * restart so nobody can mistake it for a production setup.
 *
 * <p><b>Lifetime.</b> Eight hours, inside the 24-hour ceiling the security standards
 * set. The requirements leave the exact lifetime open (OQ-10), so it is configurable
 * rather than compiled in. No refresh token is issued — the approved architecture
 * includes no refresh or logout endpoint.
 */
@Service
public class JwtService {

  private static final Logger log = LoggerFactory.getLogger(JwtService.class);
  private static final String CLAIM_ROLE = "role";
  private static final String CLAIM_EMAIL = "email";

  private final SecretKey signingKey;
  private final Duration tokenLifetime;

  public JwtService(
      @Value("${qpa.security.jwt.secret:}") String configuredSecret,
      @Value("${qpa.security.jwt.lifetime:PT8H}") Duration tokenLifetime) {
    this.tokenLifetime = tokenLifetime;
    this.signingKey = resolveSigningKey(configuredSecret);
  }

  private SecretKey resolveSigningKey(String configuredSecret) {
    if (configuredSecret == null || configuredSecret.isBlank()) {
      log.warn(
          "No JWT signing secret configured (qpa.security.jwt.secret). Generating an "
              + "ephemeral key: issued tokens will not survive a restart. Configure a "
              + "secret from your secret store before deploying.");
      byte[] generated = new byte[64];
      new SecureRandom().nextBytes(generated);
      return Keys.hmacShaKeyFor(generated);
    }
    return Keys.hmacShaKeyFor(decodeSecret(configuredSecret));
  }

  /** Accepts a base64 secret, falling back to raw UTF-8 bytes for convenience. */
  private byte[] decodeSecret(String secret) {
    try {
      byte[] decoded = Decoders.BASE64.decode(secret);
      if (decoded.length >= 32) {
        return decoded;
      }
    } catch (IllegalArgumentException ignored) {
      // Not base64; fall through to raw bytes.
    }
    byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
    if (raw.length < 32) {
      throw new IllegalStateException(
          "qpa.security.jwt.secret must be at least 32 bytes (256 bits) for HMAC-SHA256");
    }
    return raw;
  }

  /** A signed token for the user, and the instant it expires. */
  public IssuedToken issue(User user) {
    Instant issuedAt = Instant.now();
    Instant expiresAt = issuedAt.plus(tokenLifetime);

    String token =
        Jwts.builder()
            .subject(user.getUserId().toString())
            .claim(CLAIM_ROLE, user.getRole())
            .claim(CLAIM_EMAIL, user.getEmail())
            .issuedAt(Date.from(issuedAt))
            .expiration(Date.from(expiresAt))
            .signWith(signingKey)
            .compact();

    return new IssuedToken(token, expiresAt);
  }

  /**
   * Validates a token's signature and expiry and returns its principal.
   *
   * <p>Returns empty for every failure mode rather than throwing, because a caller
   * presenting a bad token is an ordinary 401 and not an exceptional condition. The
   * reason is logged at debug only: it must not reach the client.
   */
  public Optional<AuthenticatedUser> verify(String token) {
    try {
      Claims claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token)
          .getPayload();
      return Optional.of(
          new AuthenticatedUser(
              UUID.fromString(claims.getSubject()),
              claims.get(CLAIM_EMAIL, String.class),
              claims.get(CLAIM_ROLE, String.class)));
    } catch (JwtException | IllegalArgumentException e) {
      log.debug("Rejected bearer token: {}", e.getClass().getSimpleName());
      return Optional.empty();
    }
  }

  /** Generates a signing secret suitable for the configuration property. */
  public static String generateSecret() {
    byte[] key = new byte[64];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  /** A signed token and its expiry. */
  public record IssuedToken(String token, Instant expiresAt) {}

  /** The principal carried by a valid token. */
  public record AuthenticatedUser(UUID userId, String email, String role) {}
}
