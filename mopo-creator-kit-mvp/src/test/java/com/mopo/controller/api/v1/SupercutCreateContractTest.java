package com.mopo.controller.api.v1;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.SupercutRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * N4: POST /api/v1/supercuts with the exact JSON the browser's create page
 * sends must NOT come back 400 naming missing fields. The live rendered
 * test filled all three fields (YouTube URL, title, start 0 / end 60) and
 * still got a 400. Processing itself is expected to FAIL on this box (yt-dlp
 * is not installed, by decision) — the assertion is that the request is
 * accepted and reaches processing, with the honest FAILED status (CO-10).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SupercutCreateContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SupercutRepository supercutRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        supercutRepository.deleteAll();
        userRepository.deleteAll();
        userRepository.save(new User("Studio", "studio@mopo.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void createWithBrowserPayloadIsAccepted() throws Exception {
        mockMvc.perform(post("/api/v1/supercuts").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"R4 Test Supercut\","
                                + "\"sourceVideoUrl\":\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\","
                                + "\"startTimeSeconds\":0,\"endTimeSeconds\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("R4 Test Supercut"))
                .andExpect(jsonPath("$.data.status").value("FAILED"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void createWithLegacyShortFieldNamesIsAccepted() throws Exception {
        // Older frontend builds sent videoUrl/startTime/endTime; the DTO
        // carries @JsonAlias for those, so they must still bind.
        mockMvc.perform(post("/api/v1/supercuts").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Legacy Supercut\","
                                + "\"videoUrl\":\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\","
                                + "\"startTime\":4,\"endTime\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Legacy Supercut"));
    }
}
