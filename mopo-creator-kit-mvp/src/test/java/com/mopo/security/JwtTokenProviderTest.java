package com.mopo.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 1: access and refresh tokens carry a {@code type} claim and a refresh
 * token carries a {@code jti}; token generation must also work when the
 * principal is a plain String (Google sign-in's GoogleOAuthToken).
 */
class JwtTokenProviderTest {

    private JwtTokenProvider provider() {
        return new JwtTokenProvider(
                "test-secret-that-is-at-least-32-chars-long",
                86_400_000L,
                604_800_000L,
                new MockEnvironment());
    }

    private Authentication passwordAuthentication() {
        UserDetails userDetails = new User("studio@example.com", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_B2B_USER")));
        return new UsernamePasswordAuthenticationToken(
                userDetails, "password", userDetails.getAuthorities());
    }

    @Test
    void accessTokenHasAccessTypeAndNoJti() {
        JwtTokenProvider provider = provider();
        String token = provider.generateToken(passwordAuthentication());

        assertTrue(provider.validateToken(token));
        assertEquals("access", provider.getTokenType(token));
        assertTrue(provider.isAccessToken(token));
        assertFalse(provider.isRefreshToken(token));
        assertNull(provider.getJti(token));
        assertEquals("studio@example.com", provider.getUsernameFromToken(token));
        assertEquals("ROLE_B2B_USER", provider.getRolesFromToken(token));
    }

    @Test
    void refreshTokenHasRefreshTypeAndJti() {
        JwtTokenProvider provider = provider();
        String token = provider.generateRefreshToken(passwordAuthentication());

        assertTrue(provider.validateToken(token));
        assertEquals("refresh", provider.getTokenType(token));
        assertFalse(provider.isAccessToken(token));
        assertTrue(provider.isRefreshToken(token));
        assertNotNull(provider.getJti(token));
        assertEquals("studio@example.com", provider.getUsernameFromToken(token));
    }

    @Test
    void refreshTokensHaveUniqueJtis() {
        JwtTokenProvider provider = provider();
        String first = provider.generateRefreshToken(passwordAuthentication());
        String second = provider.generateRefreshToken(passwordAuthentication());
        assertNotEquals(provider.getJti(first), provider.getJti(second));
    }

    @Test
    void tamperedTokenIsInvalid() {
        JwtTokenProvider provider = provider();
        String token = provider.generateToken(passwordAuthentication());
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertFalse(provider.validateToken(tampered));
        assertNull(provider.getTokenType(tampered));
        assertFalse(provider.isAccessToken(tampered));
    }

    @Test
    void stringPrincipalAuthenticationGeneratesTokens() {
        // Google sign-in builds an Authentication whose principal is the email
        // String, not a UserDetails — previously this threw ClassCastException.
        JwtTokenProvider provider = provider();
        Authentication googleAuth = new UsernamePasswordAuthenticationToken(
                "googlefan@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_B2C_USER")));

        String access = provider.generateToken(googleAuth);
        String refresh = provider.generateRefreshToken(googleAuth);

        assertEquals("googlefan@example.com", provider.getUsernameFromToken(access));
        assertTrue(provider.isAccessToken(access));
        assertTrue(provider.isRefreshToken(refresh));
    }
}
