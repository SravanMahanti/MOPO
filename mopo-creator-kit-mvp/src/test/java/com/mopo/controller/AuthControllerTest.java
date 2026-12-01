package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Test
    void testLoginPageReturnsSuccessfully() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("type", "b2c"));
    }

    @Test
    void testLoginPageWithB2BType() throws Exception {
        mockMvc.perform(get("/login").param("type", "b2b"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("type", "b2b"));
    }

    @Test
    void testB2BLoginPage() throws Exception {
        mockMvc.perform(get("/login/b2b"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("type", "b2b"));
    }

    @Test
    void testB2CLoginPage() throws Exception {
        mockMvc.perform(get("/login/b2c"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("type", "b2c"));
    }

    @Test
    void testRegisterPageReturnsSuccessfully() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("type", "b2c"));
    }

    @Test
    void testRegisterPageWithB2BType() throws Exception {
        mockMvc.perform(get("/register").param("type", "b2b"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("type", "b2b"));
    }

    @Test
    void testB2BRegisterPage() throws Exception {
        mockMvc.perform(get("/register/b2b"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("type", "b2b"));
    }

    @Test
    void testB2CRegisterPage() throws Exception {
        mockMvc.perform(get("/register/b2c"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("type", "b2c"));
    }

    @Test
    void testSuccessfulB2CRegistration() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "New Fan")
                        .param("email", "newfan@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2c"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?type=b2c"))
                .andExpect(flash().attributeExists("success"));

        assertTrue(userRepository.existsByEmail("newfan@example.com"));
        User savedUser = userRepository.findByEmail("newfan@example.com").orElseThrow();
        assertEquals(UserRole.B2C_USER, savedUser.getRole());
    }

    @Test
    void testSuccessfulB2BRegistration() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "New Studio")
                        .param("email", "newstudio@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2b")
                        .param("companyName", "New Studio Inc"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?type=b2b"))
                .andExpect(flash().attributeExists("success"));

        assertTrue(userRepository.existsByEmail("newstudio@example.com"));
        User savedUser = userRepository.findByEmail("newstudio@example.com").orElseThrow();
        assertEquals(UserRole.B2B_USER, savedUser.getRole());
        assertEquals("New Studio Inc", savedUser.getCompanyName());
    }

    @Test
    void testB2BRegistrationFailsWithoutCompanyName() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "New Studio")
                        .param("email", "newstudio@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2b"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?type=b2b"))
                .andExpect(flash().attributeExists("error"));

        assertFalse(userRepository.existsByEmail("newstudio@example.com"));
    }

    @Test
    void testB2BRegistrationFailsWithEmptyCompanyName() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "New Studio")
                        .param("email", "newstudio@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2b")
                        .param("companyName", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?type=b2b"))
                .andExpect(flash().attributeExists("error"));

        assertFalse(userRepository.existsByEmail("newstudio@example.com"));
    }

    @Test
    void testRegistrationRejectsWeakPassword() throws Exception {
        // Phase 2, WS3: the form register now enforces the same password
        // policy as the API — the old form accepted this password.
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "Weak User")
                        .param("email", "weak@example.com")
                        .param("password", "password123")
                        .param("type", "b2c"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?type=b2c"))
                .andExpect(flash().attributeExists("error"));

        assertFalse(userRepository.existsByEmail("weak@example.com"));
    }

    @Test
    void testRegistrationRateLimitedAfterTenAttempts() throws Exception {
        // Phase 2, WS3: 10 attempts per IP per hour, then 429. A distinct
        // X-Forwarded-For IP isolates this test from the other tests in
        // this class (the limiter is a shared singleton bean).
        String ip = "203.0.113.99";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/register")
                            .header("X-Forwarded-For", ip)
                            .with(csrf())
                            .param("name", "Rate User " + i)
                            .param("email", "rate" + i + "@example.com")
                            .param("password", "Str0ng!Passw0rd")
                            .param("type", "b2c"))
                    .andExpect(status().is3xxRedirection());
        }
        mockMvc.perform(post("/register")
                        .header("X-Forwarded-For", ip)
                        .with(csrf())
                        .param("name", "Rate User 10")
                        .param("email", "rate10@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2c"))
                .andExpect(status().isTooManyRequests());

        assertFalse(userRepository.existsByEmail("rate10@example.com"));
    }

    @Test
    void testRegistrationFailsWithDuplicateEmail() throws Exception {
        // First registration
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "First User")
                        .param("email", "duplicate@example.com")
                        .param("password", "Str0ng!Passw0rd")
                        .param("type", "b2c"))
                .andExpect(status().is3xxRedirection());

        // Duplicate registration
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "Second User")
                        .param("email", "duplicate@example.com")
                        .param("password", "An0ther!Passw0rd")
                        .param("type", "b2c"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?type=b2c"))
                .andExpect(flash().attributeExists("error"));
    }
}
