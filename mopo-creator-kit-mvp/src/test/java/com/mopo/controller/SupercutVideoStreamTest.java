package com.mopo.controller;

import com.mopo.entity.Supercut;
import com.mopo.repository.SupercutRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for GET /api/v1/supercuts/{id}/video (Phase 2, WS3). The Next.js
 * supercuts pages play through this stream endpoint because the stored
 * processedVideoUrl is a local filesystem path, not a playable URL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SupercutVideoStreamTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private SupercutRepository supercutRepository;

    private Path tempFile;

    @AfterEach
    void cleanUp() throws Exception {
        if (tempFile != null) {
            Files.deleteIfExists(tempFile);
        }
    }

    @Test
    @WithMockUser(username = "video@mopo.com", roles = "B2B_USER")
    void streamsRenderedFile() throws Exception {
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "mopo-supercuts");
        Files.createDirectories(dir);
        tempFile = dir.resolve("test-stream-" + System.nanoTime() + ".mp4");
        Files.write(tempFile, "fake-mp4-bytes".getBytes());

        Supercut supercut = new Supercut("Test Clip", "https://example.com/source.mp4", 0, 10);
        supercut.setProcessedVideoUrl(tempFile.toAbsolutePath().toString());
        supercutRepository.save(supercut);

        mockMvc.perform(get("/api/v1/supercuts/" + supercut.getId() + "/video"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("video/mp4"))
                .andExpect(header().string("Content-Disposition",
                        "inline; filename=\"supercut-" + supercut.getId() + ".mp4\""))
                .andExpect(content().bytes("fake-mp4-bytes".getBytes()));
    }

    @Test
    @WithMockUser(username = "video@mopo.com", roles = "B2B_USER")
    void missingFileIs404() throws Exception {
        Supercut supercut = new Supercut("No File Clip", "https://example.com/source.mp4", 0, 10);
        supercut.setProcessedVideoUrl(
                Path.of(System.getProperty("java.io.tmpdir"), "mopo-supercuts", "does-not-exist.mp4")
                        .toAbsolutePath().toString());
        supercutRepository.save(supercut);

        mockMvc.perform(get("/api/v1/supercuts/" + supercut.getId() + "/video"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "video@mopo.com", roles = "B2B_USER")
    void remoteUrlIsNotStreamed() throws Exception {
        Supercut supercut = new Supercut("Remote Clip", "https://example.com/source.mp4", 0, 10);
        supercut.setProcessedVideoUrl("https://cdn.example.com/clip.mp4");
        supercutRepository.save(supercut);

        mockMvc.perform(get("/api/v1/supercuts/" + supercut.getId() + "/video"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "video@mopo.com", roles = "B2B_USER")
    void missingSupercutIs404() throws Exception {
        mockMvc.perform(get("/api/v1/supercuts/999999/video"))
                .andExpect(status().isNotFound());
    }
}
