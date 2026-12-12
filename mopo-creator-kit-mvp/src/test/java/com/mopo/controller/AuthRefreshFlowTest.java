package com.mopo.controller;

import com.mopo.entity.RefreshToken;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.RefreshTokenRepository;
import com.mopo.repository.UserRepository;
import com.mopo.security.JwtTokenProvider;
import com.mopo.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase 1: /auth/refresh must work WITHOUT re-authenticating against the stored
 * password hash (the old code did that and could never succeed), must rotate the
 * refresh token, must reject refresh tokens used as access tokens, and must work
 * for Google users (null password). Tokens travel in HttpOnly cookies only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthRefreshFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private User passwordUser;
    private User googleUser;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        passwordUser = userRepository.save(new User("Studio Admin", "studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        googleUser = new User("Google Fan", "googlefan@example.com", null, UserRole.B2C_USER);
        googleUser.setProvider("GOOGLE");
        googleUser.setProviderId("google-sub-123");
        googleUser = userRepository.save(googleUser);
    }

    // --- helpers ---

    private MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    /** Extract a cookie value from the Set-Cookie headers of a response. */
    private String cookieValue(MvcResult result, String name) {
        List<String> setCookie = result.getResponse().getHeaders("Set-Cookie");
        assertNotNull(setCookie, "expected Set-Cookie headers");
        for (String header : setCookie) {
            if (header.startsWith(name + "=")) {
                return header.substring(name.length() + 1, header.indexOf(';'));
            }
        }
        fail("no Set-Cookie header for " + name + " in " + setCookie);
        return null;
    }

    private Cookie newCookie(String name, String value) {
        return new Cookie(name, value);
    }

    private Authentication authenticationFor(User user) {
        return new UsernamePasswordAuthenticationToken(
                user.getEmail(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }

    // --- login issues cookies, not body tokens ---

    @Test
    void loginSetsHttpOnlyCookiesAndNoTokensInBody() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"studio@example.com\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("studio@example.com"))
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andReturn();

        List<String> setCookie = result.getResponse().getHeaders("Set-Cookie");
        assertTrue(setCookie.stream().anyMatch(h ->
                h.startsWith("mopo_token=") && h.contains("HttpOnly") && h.contains("SameSite=None") && h.contains("Secure")),
                "access cookie must be HttpOnly + SameSite=None + Secure (cross-site frontend): " + setCookie);
        assertTrue(setCookie.stream().anyMatch(h ->
                h.startsWith("mopo_refresh=") && h.contains("HttpOnly") && h.contains("SameSite=None") && h.contains("Secure")),
                "refresh cookie must be HttpOnly + SameSite=None + Secure (cross-site frontend): " + setCookie);
        assertEquals(1, refreshTokenRepository.count(), "login must record the refresh token server-side");
    }

    @Test
    void registerSetsCookies() throws Exception {
        // NOTE (Workstream C merge): the password must satisfy the Phase 1
        // registration policy (12+ chars, mixed case, digit, special) — the
        // test's purpose is cookie-setting, not password strength.
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Fan\",\"email\":\"newfan@example.com\",\"password\":\"Str0ng!Passw0rd\",\"type\":\"b2c\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("mopo_token"))
                .andExpect(cookie().exists("mopo_refresh"));
    }

    @Test
    void meWithAccessCookieReturnsUser() throws Exception {
        MvcResult loginResult = login("studio@example.com", "password");
        String access = cookieValue(loginResult, "mopo_token");

        mockMvc.perform(get("/api/v1/auth/me").cookie(newCookie("mopo_token", access)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("studio@example.com"));
    }

    // --- refresh flow ---

    @Test
    void refreshWithValidCookieIssuesNewPairAndRotatesOld() throws Exception {
        MvcResult loginResult = login("studio@example.com", "password");
        String refresh = cookieValue(loginResult, "mopo_refresh");

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("studio@example.com"))
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(cookie().exists("mopo_token"))
                .andExpect(cookie().exists("mopo_refresh"))
                .andReturn();

        // Rotation: the old refresh token must no longer work.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refresh)))
                .andExpect(status().isUnauthorized());

        // The newly issued pair works.
        String newAccess = cookieValue(refreshResult, "mopo_token");
        mockMvc.perform(get("/api/v1/auth/me").cookie(newCookie("mopo_token", newAccess)))
                .andExpect(status().isOk());
    }

    @Test
    void refreshTokenCannotBeUsedAsAccessToken() throws Exception {
        MvcResult loginResult = login("studio@example.com", "password");
        String refresh = cookieValue(loginResult, "mopo_refresh");

        mockMvc.perform(get("/api/v1/auth/me").cookie(newCookie("mopo_token", refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        MvcResult loginResult = login("studio@example.com", "password");
        String refresh = cookieValue(loginResult, "mopo_refresh");

        MvcResult logoutResult = mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loggedOut").value(true))
                .andReturn();
        assertTrue(logoutResult.getResponse().getHeaders("Set-Cookie").stream()
                        .anyMatch(h -> h.startsWith("mopo_refresh=") && h.contains("Max-Age=0")),
                "logout must clear the refresh cookie");

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidRefreshTokenRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", "this.is.not.a.valid.token")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithoutCookieRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revokedRecordCannotRefresh() throws Exception {
        String refreshJwt = jwtTokenProvider.generateRefreshToken(authenticationFor(passwordUser));
        refreshTokenService.issue(passwordUser, refreshJwt);
        refreshTokenService.revoke(refreshJwt);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refreshJwt)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRecordCannotRefresh() throws Exception {
        String refreshJwt = jwtTokenProvider.generateRefreshToken(authenticationFor(passwordUser));
        String jti = jwtTokenProvider.getJti(refreshJwt);
        refreshTokenRepository.save(new RefreshToken(jti, passwordUser, LocalDateTime.now().minusHours(1)));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refreshJwt)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenWithNoServerRecordRejected() throws Exception {
        // A correctly signed refresh JWT that was never recorded (e.g. forged
        // jti, or issued before the server-side store existed) must not refresh.
        String refreshJwt = jwtTokenProvider.generateRefreshToken(authenticationFor(passwordUser));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refreshJwt)))
                .andExpect(status().isUnauthorized());
    }

    // --- Google users (null password) ---

    @Test
    void googleUserCanRefresh() throws Exception {
        String refreshJwt = jwtTokenProvider.generateRefreshToken(authenticationFor(googleUser));
        refreshTokenService.issue(googleUser, refreshJwt);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(newCookie("mopo_refresh", refreshJwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("googlefan@example.com"))
                .andExpect(cookie().exists("mopo_token"))
                .andReturn();

        // The new access token authenticates the Google user (proves the
        // UserDetailsService null-password fix end to end).
        String access = cookieValue(result, "mopo_token");
        mockMvc.perform(get("/api/v1/auth/me").cookie(newCookie("mopo_token", access)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("googlefan@example.com"));
    }

    // --- legacy tokens without a type claim are rejected as access tokens ---

    @Test
    void legacyTokenWithoutTypeClaimCannotAuthenticate() throws Exception {
        String legacy = io.jsonwebtoken.Jwts.builder()
                .subject("studio@example.com")
                .claim("roles", "ROLE_B2B_USER")
                .issuedAt(new java.util.Date())
                .expiration(new java.util.Date(System.currentTimeMillis() + 3_600_000))
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                        jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/v1/auth/me").cookie(newCookie("mopo_token", legacy)))
                .andExpect(status().isUnauthorized());
    }
}
