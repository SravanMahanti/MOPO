package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.InstagramTokenRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.InstagramOAuthStateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InstagramAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstagramTokenRepository instagramTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private com.mopo.config.InstagramConfig instagramConfig;

    @Autowired
    private InstagramOAuthStateService stateService;

    private User b2bUser;

    @BeforeEach
    void setUp() {
        instagramTokenRepository.deleteAll();
        userRepository.deleteAll();

        b2bUser = new User("Studio Admin", "studio@mopo.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);
    }

    @AfterEach
    void resetInstagramConfig() {
        // The state tests below configure Instagram on the shared bean;
        // always restore the unconfigured test-profile state afterwards.
        instagramConfig.setClientId("");
        instagramConfig.setClientSecret("");
        instagramConfig.setRedirectUri("");
    }

    private void configureInstagram() {
        instagramConfig.setClientId("test-client-id");
        instagramConfig.setClientSecret("test-client-secret");
        instagramConfig.setRedirectUri("http://localhost:8081/b2b/instagram/callback");
    }

    @Test
    void testConnectRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2b/instagram/connect"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testConnectWhenNotConfigured() throws Exception {
        // Instagram is not configured in test profile, so it should redirect with error
        mockMvc.perform(get("/b2b/instagram/connect"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testConnectDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/instagram/connect"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackWithError() throws Exception {
        mockMvc.perform(get("/b2b/instagram/callback")
                        .param("error", "access_denied")
                        .param("error_description", "User denied access"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackWithoutCode() throws Exception {
        mockMvc.perform(get("/b2b/instagram/callback"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDisconnect() throws Exception {
        mockMvc.perform(post("/b2b/instagram/disconnect")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attributeExists("success"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testStatusPage() throws Exception {
        mockMvc.perform(get("/b2b/instagram/status"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/instagram-status"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("isConfigured"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testStatusPageDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/instagram/status"))
                .andExpect(status().isForbidden());
    }

    // --- Phase 1: OAuth state (CSRF protection) ---

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testConnectStoresStateAndIncludesItInAuthUrl() throws Exception {
        configureInstagram();
        MockHttpSession session = new MockHttpSession();

        MvcResult result = mockMvc.perform(get("/b2b/instagram/connect").session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirectedUrl = result.getResponse().getRedirectedUrl();
        assertNotNull(redirectedUrl);
        assertTrue(redirectedUrl.contains("state="), "auth URL must carry the state parameter");

        Object storedState = session.getAttribute(InstagramOAuthStateService.SESSION_ATTRIBUTE);
        assertNotNull(storedState, "state must be stored in the session");
        assertTrue(redirectedUrl.contains("state=" + storedState),
                "auth URL state must match the session state");
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackRejectsMismatchedState() throws Exception {
        configureInstagram();
        MockHttpSession session = new MockHttpSession();
        stateService.storeState(session, "correct-state-value");

        mockMvc.perform(get("/b2b/instagram/callback")
                        .session(session)
                        .param("code", "auth-code-123")
                        .param("state", "attacker-forged-state"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attribute("error",
                        org.hamcrest.Matchers.containsString("invalid state")));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackRejectsMissingState() throws Exception {
        configureInstagram();
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/b2b/instagram/callback")
                        .session(session)
                        .param("code", "auth-code-123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attribute("error",
                        org.hamcrest.Matchers.containsString("invalid state")));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackWithMatchingStateProceedsPastStateCheck() throws Exception {
        configureInstagram();
        MockHttpSession session = new MockHttpSession();
        String state = "matching-state-value";
        stateService.storeState(session, state);

        // The code exchange itself fails (no real Instagram credentials /
        // network), but the failure must come from the exchange — not from
        // the state check — proving the state gate passed.
        MvcResult result = mockMvc.perform(get("/b2b/instagram/callback")
                        .session(session)
                        .param("code", "auth-code-123")
                        .param("state", state))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://app.mopo.com/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"))
                .andReturn();

        String error = (String) result.getFlashMap().get("error");
        assertNotNull(error);
        assertFalse(error.contains("invalid state"),
                "matching state must pass the state check, but got: " + error);
        assertTrue(error.contains("Failed to connect"),
                "expected the token-exchange failure after the state check, but got: " + error);
    }
}
