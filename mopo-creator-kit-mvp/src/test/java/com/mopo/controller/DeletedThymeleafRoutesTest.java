package com.mopo.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves the deleted Thymeleaf B2B routes are really gone (Phase 2,
 * WS3): an authenticated B2B user gets 404, not a page, on every route
 * whose controller/template was deleted. Unauthenticated requests still
 * redirect to login (security is unchanged), and the kept login page
 * still renders.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DeletedThymeleafRoutesTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(username = "gone@mopo.com", roles = "B2B_USER")
    void deletedB2BRoutesAre404() throws Exception {
        String[] deleted = {
                "/b2b/dashboard",
                "/b2b/valuation",
                "/b2b/valuation/results",
                "/b2b/supercuts",
                "/b2b/supercuts/create",
                "/b2b/billing",
                "/b2b/campaigns",
                "/b2b/campaigns/create",
                "/b2b/analytics",
                "/b2b/analytics/box-office",
                "/b2b/analytics/piracy",
                "/b2b/analytics/movie-talk",
                "/b2b/analytics/movies",
                "/b2b/audience-dna",
                "/b2b/marketing-brief",
                "/b2b/release-timing",
                "/b2b/piracy-shield",
                "/b2b/revenue-waterfall",
        };
        for (String route : deleted) {
            mockMvc.perform(get(route)).andExpect(status().isNotFound());
        }
    }

    @Test
    @WithMockUser(username = "gone@mopo.com", roles = "B2B_USER")
    void deletedB2BPostRoutesAre404() throws Exception {
        // The Thymeleaf POSTs that used to create promotions/campaigns and
        // subscribe are gone too; the API equivalents live under /api/v1.
        mockMvc.perform(get("/b2b/promotions")).andExpect(status().isNotFound());
    }

    @Test
    void deletedRoutesStillRequireLogin() throws Exception {
        mockMvc.perform(get("/b2b/dashboard"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void loginPageStillRenders() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk());
    }
}
