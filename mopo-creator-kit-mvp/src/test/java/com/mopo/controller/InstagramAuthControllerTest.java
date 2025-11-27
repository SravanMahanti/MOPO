package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.InstagramTokenRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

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

    private User b2bUser;

    @BeforeEach
    void setUp() {
        instagramTokenRepository.deleteAll();
        userRepository.deleteAll();
        
        b2bUser = new User("Studio Admin", "studio@mopo.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);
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
                .andExpect(redirectedUrl("/b2b/supercuts"))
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
                .andExpect(redirectedUrl("/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCallbackWithoutCode() throws Exception {
        mockMvc.perform(get("/b2b/instagram/callback"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDisconnect() throws Exception {
        mockMvc.perform(post("/b2b/instagram/disconnect")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts"))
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
}
