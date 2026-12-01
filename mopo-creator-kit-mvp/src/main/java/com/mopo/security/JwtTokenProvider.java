package com.mopo.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    /** The old hard-coded default from application.properties — must never be usable. */
    private static final String KNOWN_DEFAULT_SECRET =
            "mopo-super-secret-key-for-jwt-tokens-must-be-at-least-256-bits-long-for-HS256";

    /** Token-type claim values. Access and refresh tokens are not interchangeable. */
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long jwtExpirationMs;
    private final long refreshExpirationMs;

    public JwtTokenProvider(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration-ms}") long jwtExpirationMs,
            @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs,
            Environment environment) {
        boolean prod = environment.acceptsProfiles(Profiles.of("prod"));
        if (secret == null || secret.isBlank()) {
            if (prod) {
                throw new IllegalStateException(
                        "JWT_SECRET must be set in production (random string, at least 32 characters). "
                        + "Generate one with: openssl rand -base64 48");
            }
            log.warn("JWT_SECRET is not set — using an ephemeral dev-only key. "
                    + "Tokens will not survive restarts and this must never be used in production.");
            secret = java.util.UUID.randomUUID() + java.util.UUID.randomUUID().toString();
        }
        if (secret.length() < 32 || KNOWN_DEFAULT_SECRET.equals(secret)) {
            if (prod) {
                throw new IllegalStateException(
                        "JWT_SECRET must be a random string of at least 32 characters (256-bit) "
                        + "and must not be the old hard-coded default.");
            }
            log.warn("JWT_SECRET is shorter than 32 characters — dev/test only, never production.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.jwtExpirationMs = jwtExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String generateToken(Authentication authentication) {
        return Jwts.builder()
                .subject(authentication.getName())
                .claim("roles", rolesOf(authentication))
                .claim("type", TYPE_ACCESS)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(key)
                .compact();
    }

    public String generateRefreshToken(Authentication authentication) {
        return Jwts.builder()
                .subject(authentication.getName())
                .claim("type", TYPE_REFRESH)
                .id(UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshExpirationMs))
                .signWith(key)
                .compact();
    }

    /** Refresh-token lifetime, so callers can store the matching server-side record. */
    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }

    public String getUsernameFromToken(String token) {
        return parse(token).getSubject();
    }

    public String getRolesFromToken(String token) {
        return parse(token).get("roles", String.class);
    }

    /** The {@code type} claim: {@code "access"}, {@code "refresh"}, or null if absent/unparseable. */
    public String getTokenType(String token) {
        try {
            return parse(token).get("type", String.class);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    /** The {@code jti} claim of a refresh token (null for access tokens / unparseable tokens). */
    public String getJti(String token) {
        try {
            return parse(token).getId();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isAccessToken(String token) {
        return TYPE_ACCESS.equals(getTokenType(token));
    }

    public boolean isRefreshToken(String token) {
        return TYPE_REFRESH.equals(getTokenType(token));
    }

    public boolean validateToken(String token) {
        try {
            parse(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
    }

    /**
     * Roles for the token. Works for both {@link UserDetails} principals (password login)
     * and plain-String principals (Google sign-in, whose {@code GoogleOAuthToken} carries
     * no {@code UserDetails} — previously this cast threw {@code ClassCastException}
     * and Google sign-in always failed).
     */
    private String rolesOf(Authentication authentication) {
        if (authentication.getPrincipal() instanceof UserDetails userDetails) {
            return userDetails.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.joining(","));
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));
    }
}
