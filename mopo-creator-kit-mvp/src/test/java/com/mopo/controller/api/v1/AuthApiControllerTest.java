package com.mopo.controller.api.v1;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.User;
import com.mopo.repository.EmailVerificationTokenRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.EmailVerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase 1 registration hardening: password rules, per-IP rate limiting,
 * and email verification, exercised through the real API endpoints.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthApiControllerTest {

    private static final String STRONG_PASSWORD = "Str0ng!Passw0rd";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private EmailVerificationService emailVerificationService;

    @BeforeEach
    void setUp() {
        tokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    private String registerJson(String email, String password, String ip) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test User",
                                "email", email,
                                "password", password,
                                "type", "b2c"))))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void registerWithStrongPasswordSucceedsAndIsUnverified() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .header("X-Forwarded-For", "10.0.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test User",
                                "email", "new@example.com",
                                "password", STRONG_PASSWORD,
                                "type", "b2c"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.emailVerified").value(false))
                // Phase 1 auth transport: tokens travel in HttpOnly cookies,
                // not in the JSON body (body token is null).
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(header().string("Set-Cookie", containsString("mopo_token=")))
                .andReturn();

        // A verification token was issued for the new user.
        User user = userRepository.findByEmailIgnoreCase("new@example.com").orElseThrow();
        assertEquals(1, tokenRepository.count());
        assertFalse(user.isEmailVerified());
    }

    @Test
    void registerWithWeakPasswordIsRejected() throws Exception {
        String[] weak = {"short", "alllowercase1!", "ALLUPPERCASE1!", "NoDigitsHere!!", "NoSpecial12345"};
        for (int i = 0; i < weak.length; i++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .with(csrf())
                            .header("X-Forwarded-For", "10.0.0.2")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", "Test User",
                                    "email", "weak" + i + "@example.com",
                                    "password", weak[i],
                                    "type", "b2c"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.error").value(
                            "Password must be at least 12 characters and include an upper-case letter, "
                            + "a lower-case letter, a digit, and a special character"));
        }
        assertEquals(0, userRepository.count());
    }

    @Test
    void registerRateLimitReturns429AfterTenAttemptsFromSameIp() throws Exception {
        // Ten attempts (weak passwords — each still consumes budget) succeed
        // in reaching validation; the eleventh is rate-limited.
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .with(csrf())
                            .header("X-Forwarded-For", "10.0.0.3")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", "Test User",
                                    "email", "rate" + i + "@example.com",
                                    "password", "weak",
                                    "type", "b2c"))))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .header("X-Forwarded-For", "10.0.0.3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test User",
                                "email", "rate10@example.com",
                                "password", STRONG_PASSWORD,
                                "type", "b2c"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false));

        // A different IP is unaffected.
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .header("X-Forwarded-For", "10.0.0.4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test User",
                                "email", "other-ip@example.com",
                                "password", STRONG_PASSWORD,
                                "type", "b2c"))))
                .andExpect(status().isOk());
    }

    @Test
    void verifyEmailWithValidTokenMarksUserVerified() throws Exception {
        String body = registerJson("verifyme@example.com", STRONG_PASSWORD, "10.0.0.5");
        JsonNode json = objectMapper.readTree(body);
        assertTrue(json.path("success").asBoolean());

        User user = userRepository.findByEmailIgnoreCase("verifyme@example.com").orElseThrow();
        assertFalse(user.isEmailVerified());

        // Issue a fresh token directly (the registration-time token's raw
        // value is only in the logs — the stub sender — so mint one here).
        String rawToken = emailVerificationService.createTokenAndSend(user);

        mockMvc.perform(get("/api/v1/auth/verify-email").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.emailVerified").value(true));

        assertTrue(userRepository.findById(user.getId()).orElseThrow().isEmailVerified());
    }

    @Test
    void verifyEmailWithBadTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/auth/verify-email").param("token", "not-a-real-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void resendVerificationAlwaysSucceedsWithoutRevealingExistence() throws Exception {
        // Unknown email: still 200, generic message.
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "nobody@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Known unverified email: a fresh token is issued.
        registerJson("resend@example.com", STRONG_PASSWORD, "10.0.0.6");
        assertEquals(1, tokenRepository.count());
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "resend@example.com"))))
                .andExpect(status().isOk());
        assertEquals(1, tokenRepository.count());
    }

    @Test
    void registerWithoutCsrfIsForbiddenAndCreatesNoUser() throws Exception {
        // BR-7: a registration POST with no CSRF token must be denied by the
        // CSRF filter BEFORE the controller runs, so no user row may be
        // inserted (a denied request must not squat the email).
        String email = "nocsrf-" + System.nanoTime() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "10.9.9.9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test User",
                                "email", email,
                                "password", STRONG_PASSWORD,
                                "type", "b2c"))))
                .andExpect(status().isForbidden());
        assertFalse(userRepository.existsByEmailIgnoreCase(email),
                "a CSRF-denied registration must not create a user row");
    }
}
