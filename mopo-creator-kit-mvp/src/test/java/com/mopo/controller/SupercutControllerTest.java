package com.mopo.controller;

import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.SupercutRepository;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SupercutControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SupercutRepository supercutRepository;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User b2bUser;
    private Promotion testPromotion;

    @BeforeEach
    void setUp() {
        supercutRepository.deleteAll();
        promotionRepository.deleteAll();
        userRepository.deleteAll();
        
        b2bUser = new User("Studio Admin", "studio@mopo.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);
        
        testPromotion = new Promotion("Test Movie", "Test Description", "/img/test.jpg", "https://example.com/trailer.mp4");
        promotionRepository.save(testPromotion);
    }

    @Test
    void testSupercutsPageRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2b/supercuts"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testSupercutsPageAccessWithB2BRole() throws Exception {
        mockMvc.perform(get("/b2b/supercuts"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/supercuts"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("supercuts"))
                .andExpect(model().attributeExists("promotions"))
                .andExpect(model().attributeExists("isInstagramConnected"))
                .andExpect(model().attributeExists("isInstagramConfigured"))
                .andExpect(model().attributeExists("isFFmpegAvailable"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testSupercutsPageAccessDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/supercuts"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreateSupercutPage() throws Exception {
        mockMvc.perform(get("/b2b/supercuts/create"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/create-supercut"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("promotions"))
                .andExpect(model().attributeExists("isFFmpegAvailable"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreateSupercutPageWithPromotionId() throws Exception {
        mockMvc.perform(get("/b2b/supercuts/create")
                        .param("promotionId", testPromotion.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/create-supercut"))
                .andExpect(model().attribute("selectedPromotionId", testPromotion.getId()));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreateSupercutInvalidDuration() throws Exception {
        mockMvc.perform(post("/b2b/supercuts")
                        .with(csrf())
                        .param("title", "Test Supercut")
                        .param("videoUrl", "https://example.com/video.mp4")
                        .param("startTime", "10")
                        .param("endTime", "5")) // Invalid: start > end
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/create"))
                .andExpect(flash().attributeExists("error"));

        assertEquals(0, supercutRepository.count());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreateSupercutTooShort() throws Exception {
        mockMvc.perform(post("/b2b/supercuts")
                        .with(csrf())
                        .param("title", "Test Supercut")
                        .param("videoUrl", "https://example.com/video.mp4")
                        .param("startTime", "0")
                        .param("endTime", "2")) // Too short (less than 3 seconds)
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/create"))
                .andExpect(flash().attributeExists("error"));

        assertEquals(0, supercutRepository.count());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testCreateSupercutTooLong() throws Exception {
        mockMvc.perform(post("/b2b/supercuts")
                        .with(csrf())
                        .param("title", "Test Supercut")
                        .param("videoUrl", "https://example.com/video.mp4")
                        .param("startTime", "0")
                        .param("endTime", "100")) // Too long (more than 90 seconds)
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/create"))
                .andExpect(flash().attributeExists("error"));

        assertEquals(0, supercutRepository.count());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testViewSupercut() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.READY);
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(get("/b2b/supercuts/" + supercut.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/view-supercut"))
                .andExpect(model().attributeExists("supercut"))
                .andExpect(model().attributeExists("isInstagramConnected"))
                .andExpect(model().attributeExists("canPublish"))
                .andExpect(model().attributeExists("defaultCaption"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testViewSupercutNotFound() throws Exception {
        mockMvc.perform(get("/b2b/supercuts/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testStreamProcessedVideo() throws Exception {
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "mopo-supercuts");
        Files.createDirectories(dir);
        Path file = dir.resolve("test-supercut-" + UUID.randomUUID() + ".mp4");
        Files.write(file, new byte[]{0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70}); // minimal ftyp-ish bytes

        Supercut supercut = new Supercut("Stream Test", "https://example.com/video.mp4", 0, 10);
        supercut.setStatus(SupercutStatus.READY);
        supercut.setProcessedVideoUrl(file.toAbsolutePath().toString());
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(get("/b2b/supercuts/" + supercut.getId() + "/video"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "video/mp4"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testStreamProcessedVideoNotFound() throws Exception {
        mockMvc.perform(get("/b2b/supercuts/999999/video"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testDeleteSupercut() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut = supercutRepository.save(supercut);
        Long supercutId = supercut.getId();

        mockMvc.perform(post("/b2b/supercuts/" + supercutId + "/delete")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts"))
                .andExpect(flash().attributeExists("success"));

        assertFalse(supercutRepository.findById(supercutId).isPresent());
    }

    @Test
    void testCreateSupercutRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/b2b/supercuts")
                        .with(csrf())
                        .param("title", "Test Supercut")
                        .param("videoUrl", "https://example.com/video.mp4")
                        .param("startTime", "0")
                        .param("endTime", "30"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testCreateSupercutDeniedForB2CUser() throws Exception {
        mockMvc.perform(post("/b2b/supercuts")
                        .with(csrf())
                        .param("title", "Test Supercut")
                        .param("videoUrl", "https://example.com/video.mp4")
                        .param("startTime", "0")
                        .param("endTime", "30"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testPublishToInstagramWithoutConnection() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.READY);
        supercut.setProcessedVideoUrl("/tmp/test.mp4");
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(post("/b2b/supercuts/" + supercut.getId() + "/publish")
                        .with(csrf())
                        .param("caption", "Test caption"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testReprocessFailedSupercut() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.FAILED);
        supercut.setErrorMessage("Previous error message");
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(post("/b2b/supercuts/" + supercut.getId() + "/reprocess")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/" + supercut.getId()));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testReprocessPendingSupercut() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.PENDING);
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(post("/b2b/supercuts/" + supercut.getId() + "/reprocess")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/" + supercut.getId()));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testViewSupercutWithErrorMessage() throws Exception {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.FAILED);
        supercut.setErrorMessage("Video processing failed. Please check that the video URL is accessible.");
        supercut = supercutRepository.save(supercut);

        mockMvc.perform(get("/b2b/supercuts/" + supercut.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/view-supercut"))
                .andExpect(model().attributeExists("supercut"));
        
        // Verify the supercut has error message
        Supercut savedSupercut = supercutRepository.findById(supercut.getId()).orElseThrow();
        assertNotNull(savedSupercut.getErrorMessage());
        assertEquals("Video processing failed. Please check that the video URL is accessible.", savedSupercut.getErrorMessage());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testSupercutStatusTransitions() throws Exception {
        // Create a supercut and verify initial status
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut = supercutRepository.save(supercut);
        assertEquals(SupercutStatus.PENDING, supercut.getStatus());

        // View the supercut
        mockMvc.perform(get("/b2b/supercuts/" + supercut.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/view-supercut"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testReprocessSupercutNotFound() throws Exception {
        mockMvc.perform(post("/b2b/supercuts/99999/reprocess")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/supercuts/99999"))
                .andExpect(flash().attributeExists("error"));
    }
}
