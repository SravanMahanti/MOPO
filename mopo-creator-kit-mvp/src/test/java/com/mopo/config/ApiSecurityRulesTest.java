package com.mopo.config;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.security.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase 1 security-rules tests: the endpoints Phase 0 locked down really do
 * require authentication, Bearer tokens are no longer accepted (cookie-only
 * transport), and state-changing API calls require a CSRF token.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
// The csrf() test postprocessor globally replaces the shared CsrfFilter's
// repository (via reflection) with a session-based test repository — and never
// restores it. Any earlier test class using .with(csrf()) therefore leaves the
// filter without the real CookieCsrfTokenRepository, so this class's cookie
// assertion would fail depending on test execution order. Force a fresh
// ApplicationContext (with the real repository) for this class. The production
// behaviour is unaffected: the mutation only exists under spring-security-test.
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ApiSecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private User b2bUser;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        b2bUser = userRepository.save(new User("Studio Admin", "studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
    }

    private String accessTokenFor(User user) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                user.getEmail(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        return jwtTokenProvider.generateToken(authentication);
    }

    @Test
    void lockedDownEndpointsRequireAuth() throws Exception {
        // Phase 0 locked these down; they must not be reachable anonymously.
        mockMvc.perform(get("/api/v1/analytics/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/social/watchlist")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/social/favorites")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/social/my-activity")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/gamification/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void publicEndpointsStayPublic() throws Exception {
        mockMvc.perform(get("/api/v1/movies")).andExpect(status().isOk());
    }

    @Test
    void accessCookieAuthenticatesButBearerDoesNot() throws Exception {
        String access = accessTokenFor(b2bUser);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie("mopo_token", access)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("studio@example.com"));
    }

    @Test
    void refreshTokenAsBearerIsRejected() throws Exception {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                b2bUser.getEmail(), null,
                List.of(new SimpleGrantedAuthority("ROLE_B2B_USER")));
        String refresh = jwtTokenProvider.generateRefreshToken(authentication);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie("mopo_token", refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiPostWithoutCsrfTokenIsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"studio@example.com\",\"password\":\"password\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void apiPostWithCsrfTokenPassesCsrfCheck() throws Exception {
        // Wrong password → 401 from the controller proves the request got past
        // the CSRF filter (a missing/invalid CSRF token would be 403 instead).
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"studio@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfEndpointIssuesToken() throws Exception {
        var result = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.csrfToken").exists())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn();
        // Cross-site frontend (Vercel -> Render): without SameSite=None +
        // Secure the browser never sends this cookie on POSTs and every
        // sign-in 403s. (Assert on the cookie object: MockMvc's Set-Cookie
        // header does not serialize cookie attributes.)
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        assertEquals("None", xsrf.getAttribute("SameSite"));
        assertTrue(xsrf.getSecure());
    }
}
