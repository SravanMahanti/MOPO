package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieListItemRepository;
import com.mopo.repository.MovieListRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieListService;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * BR-18 (list-create SQL leak) and BR-11 (list reorder endpoint).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MovieListApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private MovieListRepository movieListRepository;

    @Autowired
    private MovieListItemRepository movieListItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieListService movieListService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User fan;
    private Movie movieA;
    private Movie movieB;

    @BeforeEach
    void setUp() {
        movieListItemRepository.deleteAll();
        movieListRepository.deleteAll();
        movieRepository.deleteAll();
        userRepository.deleteAll();

        fan = userRepository.save(new User("Fan", "fan@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));
        movieA = movieRepository.save(new Movie("RRR", "Desc", "/img/rrr.jpg",
                LocalDate.of(2022, 3, 25)));
        movieB = movieRepository.save(new Movie("Kalki 2898 AD", "Desc", "/img/kalki.jpg",
                LocalDate.of(2024, 6, 27)));
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void createListWithBlankTitleIs400WithoutSql() throws Exception {
        // BR-18: a blank title must be rejected with a clean message — the
        // raw DB constraint text must never reach the client.
        MvcResult result = mockMvc.perform(post("/api/v1/lists").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"description\":\"x\",\"isPublic\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("title is required"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertFalse(body.toLowerCase().contains("constraint"),
                "raw SQL/constraint text must not leak: " + body);
        assertFalse(body.toLowerCase().contains("null value"),
                "raw SQL/constraint text must not leak: " + body);
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void reorderWithMovieIdsPersistsOrder() throws Exception {
        // BR-11: PUT /lists/{id}/reorder with an ordered movieIds list.
        Long listId = movieListService.createList(fan.getId(), "My List", "", false).getId();
        movieListService.addMovieToList(listId, fan.getId(), movieA.getId(), null);
        movieListService.addMovieToList(listId, fan.getId(), movieB.getId(), null);

        mockMvc.perform(put("/api/v1/lists/" + listId + "/reorder").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieIds\":[" + movieB.getId() + "," + movieA.getId() + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/lists/" + listId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].movieId").value(movieB.getId().intValue()))
                .andExpect(jsonPath("$.data.items[1].movieId").value(movieA.getId().intValue()));
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void reorderWithPositionsMapPersistsOrder() throws Exception {
        // BR-11: the frontend drag-and-drop sends {positions: {movieId:
        // position}} — the endpoint must accept that shape too.
        Long listId = movieListService.createList(fan.getId(), "My List", "", false).getId();
        movieListService.addMovieToList(listId, fan.getId(), movieA.getId(), null);
        movieListService.addMovieToList(listId, fan.getId(), movieB.getId(), null);

        mockMvc.perform(put("/api/v1/lists/" + listId + "/reorder").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"positions\":{\"" + movieB.getId() + "\":1,\"" + movieA.getId() + "\":2}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/lists/" + listId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].movieId").value(movieB.getId().intValue()))
                .andExpect(jsonPath("$.data.items[1].movieId").value(movieA.getId().intValue()));
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void reorderWithNoOrderIs400() throws Exception {
        Long listId = movieListService.createList(fan.getId(), "My List", "", false).getId();

        mockMvc.perform(put("/api/v1/lists/" + listId + "/reorder").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void getListReturnsAuthorFieldsAndEnrichedItems() throws Exception {
        // BU-10: the detail page reads authorId/authorName/movieCount and
        // renders items with movieTitle/posterUrl/year. Before this fix the
        // backend sent none of them, so authorId was undefined, isOwner was
        // always false (no Add Movies / Edit / Delete buttons) and the
        // movie rows never rendered.
        Long listId = movieListService.createList(fan.getId(), "My List", "", false).getId();
        movieListService.addMovieToList(listId, fan.getId(), movieA.getId(), null);
        movieListService.addMovieToList(listId, fan.getId(), movieB.getId(), null);

        mockMvc.perform(get("/api/v1/lists/" + listId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorId").value(fan.getId().intValue()))
                .andExpect(jsonPath("$.data.authorName").value("Fan"))
                .andExpect(jsonPath("$.data.movieCount").value(2))
                .andExpect(jsonPath("$.data.items[0].movieId").value(movieA.getId().intValue()))
                .andExpect(jsonPath("$.data.items[0].movieTitle").value("RRR"))
                .andExpect(jsonPath("$.data.items[0].posterUrl").value("/img/rrr.jpg"))
                .andExpect(jsonPath("$.data.items[0].year").value(2022))
                .andExpect(jsonPath("$.data.items[1].movieTitle").value("Kalki 2898 AD"))
                .andExpect(jsonPath("$.data.items[1].year").value(2024));
    }
}
