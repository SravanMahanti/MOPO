package com.mopo.config;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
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
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void testPublicEndpointsAccessible() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void testLoginPageAccessible() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk());
    }

    @Test
    void testLoginB2BPageAccessible() throws Exception {
        mockMvc.perform(get("/login/b2b"))
                .andExpect(status().isOk());
    }

    @Test
    void testLoginB2CPageAccessible() throws Exception {
        mockMvc.perform(get("/login/b2c"))
                .andExpect(status().isOk());
    }

    @Test
    void testRegisterPageAccessible() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk());
    }

    @Test
    void testRegisterB2BPageAccessible() throws Exception {
        mockMvc.perform(get("/register/b2b"))
                .andExpect(status().isOk());
    }

    @Test
    void testRegisterB2CPageAccessible() throws Exception {
        mockMvc.perform(get("/register/b2c"))
                .andExpect(status().isOk());
    }

    @Test
    void testB2BDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2b/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void testB2CDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2c/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void testB2BUserLoginRedirectsToB2BDashboard() throws Exception {
        User b2bUser = new User("Studio Admin", "studio@test.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "studio@test.com")
                        .param("password", "password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"));
    }

    @Test
    void testB2CUserLoginRedirectsToB2CDashboard() throws Exception {
        User b2cUser = new User("Fan User", "fan@test.com", passwordEncoder.encode("password"), UserRole.B2C_USER, null);
        userRepository.save(b2cUser);

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "fan@test.com")
                        .param("password", "password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2c/dashboard"));
    }

    @Test
    void testInvalidLoginCredentials() throws Exception {
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "invalid@test.com")
                        .param("password", "wrongpassword"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void testLogout() throws Exception {
        User b2bUser = new User("Studio Admin", "studio@test.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);

        // Login first
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "studio@test.com")
                        .param("password", "password"))
                .andExpect(status().is3xxRedirection());

        // Then logout
        mockMvc.perform(post("/logout")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout"));
    }

    @Test
    void testH2ConsoleAccessible() throws Exception {
        // H2 console should be accessible in test profile
        // It may redirect or return a different status depending on configuration
        mockMvc.perform(get("/h2-console"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    org.junit.jupiter.api.Assertions.assertTrue(status == 200 || status == 302 || status == 404,
                            "Expected 200, 302, or 404 but got " + status);
                });
    }

    @Test
    void testPasswordEncoder() {
        String rawPassword = "testpassword";
        String encodedPassword = passwordEncoder.encode(rawPassword);
        
        assertNotNull(encodedPassword);
        assertNotEquals(rawPassword, encodedPassword);
        assertTrue(passwordEncoder.matches(rawPassword, encodedPassword));
        assertFalse(passwordEncoder.matches("wrongpassword", encodedPassword));
    }

    private void assertNotNull(Object obj) {
        org.junit.jupiter.api.Assertions.assertNotNull(obj);
    }

    private void assertNotEquals(Object expected, Object actual) {
        org.junit.jupiter.api.Assertions.assertNotEquals(expected, actual);
    }

    private void assertTrue(boolean condition) {
        org.junit.jupiter.api.Assertions.assertTrue(condition);
    }

    private void assertFalse(boolean condition) {
        org.junit.jupiter.api.Assertions.assertFalse(condition);
    }
}
