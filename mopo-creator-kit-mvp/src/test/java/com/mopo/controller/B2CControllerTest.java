package com.mopo.controller;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.PromotionRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class B2CControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User b2cUser;
    private Promotion testPromotion;

    @BeforeEach
    void setUp() {
        promotionRepository.deleteAll();
        userRepository.deleteAll();
        
        b2cUser = new User("Fan User", "fan@mopo.com", passwordEncoder.encode("password"), UserRole.B2C_USER, null);
        userRepository.save(b2cUser);
        
        testPromotion = promotionRepository.save(new Promotion("Test Movie", "Test Description", "/img/test.jpg"));
    }

    @Test
    void testDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2c/dashboard"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testDashboardAccessWithB2CRole() throws Exception {
        mockMvc.perform(get("/b2c/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2c/dashboard"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("promotions"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDashboardAccessDeniedForB2BUser() throws Exception {
        mockMvc.perform(get("/b2c/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testViewPromotion() throws Exception {
        mockMvc.perform(get("/b2c/promotions/" + testPromotion.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2c/promotion-details"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("promotion"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testViewPromotionNotFound() throws Exception {
        mockMvc.perform(get("/b2c/promotions/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2c/dashboard"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testViewPromotionDeniedForB2BUser() throws Exception {
        mockMvc.perform(get("/b2c/promotions/" + testPromotion.getId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void testViewPromotionRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2c/promotions/" + testPromotion.getId()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testDashboardShowsAllPromotions() throws Exception {
        // Add more promotions
        promotionRepository.save(new Promotion("Movie 2", "Description 2", "/img/movie2.jpg"));
        promotionRepository.save(new Promotion("Movie 3", "Description 3", "/img/movie3.jpg"));

        mockMvc.perform(get("/b2c/dashboard"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("promotions"));
    }
}
