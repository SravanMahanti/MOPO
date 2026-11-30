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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class B2BControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User b2bUser;

    @BeforeEach
    void setUp() {
        promotionRepository.deleteAll();
        userRepository.deleteAll();

        b2bUser = new User("Studio Admin", "studio@mopo.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);
    }

    /**
     * Promotions used by the delete/edit/update tests must belong to the
     * authenticated B2B user: B2BController scopes those actions with
     * findByIdAndOwnerId(...), so an ownerless promotion is (correctly)
     * treated as not found and the action is skipped.
     */
    private Promotion saveOwnedPromotion(String title, String description, String imageUrl) {
        Promotion promotion = new Promotion(title, description, imageUrl);
        promotion.setOwner(b2bUser);
        return promotionRepository.save(promotion);
    }

    @Test
    void testDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2b/dashboard"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDashboardAccessWithB2BRole() throws Exception {
        mockMvc.perform(get("/b2b/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/dashboard"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("promotions"))
                .andExpect(model().attributeExists("totalPromotions"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testDashboardAccessDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreatePromotion() throws Exception {
        mockMvc.perform(post("/b2b/promotions")
                        .with(csrf())
                        .param("title", "New Movie Promo")
                        .param("description", "Exciting new movie promotion")
                        .param("imageUrl", "/img/new-movie.jpg"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"))
                .andExpect(flash().attributeExists("success"));

        assertEquals(1, promotionRepository.count());
        Promotion savedPromotion = promotionRepository.findAll().stream().findFirst().orElseThrow();
        assertEquals("New Movie Promo", savedPromotion.getTitle());
        assertEquals("Exciting new movie promotion", savedPromotion.getDescription());
        assertEquals("/img/new-movie.jpg", savedPromotion.getImageUrl());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreatePromotionWithoutImageUrl() throws Exception {
        mockMvc.perform(post("/b2b/promotions")
                        .with(csrf())
                        .param("title", "Movie Without Image")
                        .param("description", "Promotion without image"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"));

        assertEquals(1, promotionRepository.count());
        Promotion savedPromotion = promotionRepository.findAll().stream().findFirst().orElseThrow();
        assertEquals("Movie Without Image", savedPromotion.getTitle());
        assertNull(savedPromotion.getImageUrl());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDeletePromotion() throws Exception {
        Promotion promotion = saveOwnedPromotion("Test Movie", "Test Description", "/img/test.jpg");
        Long promotionId = promotion.getId();

        mockMvc.perform(post("/b2b/promotions/" + promotionId + "/delete")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"))
                .andExpect(flash().attributeExists("success"));

        assertFalse(promotionRepository.findById(promotionId).isPresent());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testEditPromotionPage() throws Exception {
        Promotion promotion = saveOwnedPromotion("Test Movie", "Test Description", "/img/test.jpg");

        mockMvc.perform(get("/b2b/promotions/" + promotion.getId() + "/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/edit-promotion"))
                .andExpect(model().attributeExists("promotion"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testEditPromotionPageNotFound() throws Exception {
        mockMvc.perform(get("/b2b/promotions/999/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testUpdatePromotion() throws Exception {
        Promotion promotion = saveOwnedPromotion("Original Title", "Original Description", "/img/original.jpg");

        mockMvc.perform(post("/b2b/promotions/" + promotion.getId() + "/edit")
                        .with(csrf())
                        .param("title", "Updated Title")
                        .param("description", "Updated Description")
                        .param("imageUrl", "/img/updated.jpg"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"))
                .andExpect(flash().attributeExists("success"));

        Promotion updatedPromotion = promotionRepository.findById(promotion.getId()).orElseThrow();
        assertEquals("Updated Title", updatedPromotion.getTitle());
        assertEquals("Updated Description", updatedPromotion.getDescription());
        assertEquals("/img/updated.jpg", updatedPromotion.getImageUrl());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testUpdateNonExistentPromotion() throws Exception {
        mockMvc.perform(post("/b2b/promotions/999/edit")
                        .with(csrf())
                        .param("title", "Updated Title")
                        .param("description", "Updated Description"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/dashboard"));
    }

    @Test
    void testCreatePromotionRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/b2b/promotions")
                        .with(csrf())
                        .param("title", "New Movie")
                        .param("description", "Description"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testCreatePromotionDeniedForB2CUser() throws Exception {
        mockMvc.perform(post("/b2b/promotions")
                        .with(csrf())
                        .param("title", "New Movie")
                        .param("description", "Description"))
                .andExpect(status().isForbidden());
    }
}
