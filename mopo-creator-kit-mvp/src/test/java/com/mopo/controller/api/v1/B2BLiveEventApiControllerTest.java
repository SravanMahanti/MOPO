package com.mopo.controller.api.v1;

import com.mopo.entity.LiveEvent;
import com.mopo.entity.LiveEventKind;
import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.LiveEventRepository;
import com.mopo.repository.MovieRepository;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * BR-19: the live-event DELETE endpoint exists at
 * DELETE /api/v1/b2b/live-events/{id} (owner/Admin only). The audit's 302
 * came from calling DELETE /b2b/live-events/1 without the /api/v1 prefix
 * (an unmapped path, pre-/error fix). These tests pin the real endpoint:
 * owner deletes, non-owner gets 404, anonymous gets 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class B2BLiveEventApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private LiveEventRepository liveEventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Movie movie;
    private User b2bUser;

    @BeforeEach
    void setUp() {
        liveEventRepository.deleteAll();
        movieRepository.deleteAll();
        userRepository.deleteAll();

        movie = new Movie("RRR", "A fictional story about two revolutionaries",
                "/img/rrr.jpg", LocalDate.of(2022, 3, 25));
        movie.setTmdbId(635);
        movieRepository.save(movie);

        b2bUser = userRepository.save(new User("Studio Admin", "studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        userRepository.save(new User("Other Studio", "other@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Inc"));
    }

    private LiveEvent createEvent(User owner) {
        LiveEvent event = new LiveEvent();
        event.setTitle("Audio Launch Live");
        event.setKind(LiveEventKind.STREAM);
        event.setScheduledAt(LocalDateTime.now().plusDays(1));
        event.setMovie(movie);
        event.setCreatedBy(owner);
        return liveEventRepository.save(event);
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void ownerCanDeleteLiveEvent() throws Exception {
        LiveEvent event = createEvent(b2bUser);

        mockMvc.perform(delete("/api/v1/b2b/live-events/" + event.getId()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertFalse(liveEventRepository.existsById(event.getId()));
    }

    @Test
    @WithMockUser(username = "other@example.com", roles = "B2B_USER")
    void nonOwnerB2bCannotDeleteLiveEvent() throws Exception {
        LiveEvent event = createEvent(b2bUser);

        mockMvc.perform(delete("/api/v1/b2b/live-events/" + event.getId()).with(csrf()))
                .andExpect(status().isNotFound());

        assertTrue(liveEventRepository.existsById(event.getId()));
    }

    @Test
    void anonymousDeleteGets401NotRedirect() throws Exception {
        LiveEvent event = createEvent(b2bUser);

        mockMvc.perform(delete("/api/v1/b2b/live-events/" + event.getId()).with(csrf()))
                .andExpect(status().isUnauthorized());

        assertTrue(liveEventRepository.existsById(event.getId()));
    }
}
