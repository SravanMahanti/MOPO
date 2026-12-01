package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.InstagramOAuthStateService;
import com.mopo.service.InstagramService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/b2b/instagram")
public class InstagramAuthController {

    private static final Logger logger = LoggerFactory.getLogger(InstagramAuthController.class);

    private final InstagramService instagramService;
    private final UserRepository userRepository;
    private final InstagramOAuthStateService stateService;
    private final String frontendUrl;

    public InstagramAuthController(InstagramService instagramService, UserRepository userRepository,
                                   InstagramOAuthStateService stateService,
                                   @Value("${mopo.web.frontend-url:https://app.mopo.com}") String frontendUrl) {
        this.instagramService = instagramService;
        this.userRepository = userRepository;
        this.stateService = stateService;
        this.frontendUrl = frontendUrl;
    }

    /**
     * Where the OAuth flow sends the user afterwards (Phase 2, WS3).
     * The B2B Thymeleaf supercuts page is deleted, so the flow returns
     * to the Next.js supercuts page. Flash messages do not survive the
     * cross-origin redirect — the Next page does not show them (yet).
     */
    private String frontendSupercutsUrl() {
        return frontendUrl + "/b2b/supercuts";
    }

    @GetMapping("/connect")
    public String initiateInstagramAuth(Authentication authentication, RedirectAttributes redirectAttributes,
                                        HttpSession session) {
        if (!instagramService.isConfigured()) {
            redirectAttributes.addFlashAttribute("error", 
                "Instagram integration is not configured. Please contact your administrator.");
            return "redirect:" + frontendSupercutsUrl();
        }
        
        try {
            // CSRF protection (Phase 1): per-connect state, stored in the
            // session and validated on the callback.
            String state = stateService.generateState();
            stateService.storeState(session, state);
            String authUrl = instagramService.getAuthorizationUrl(state);
            return "redirect:" + authUrl;
        } catch (Exception e) {
            logger.error("Failed to initiate Instagram auth", e);
            redirectAttributes.addFlashAttribute("error", "Failed to connect to Instagram: " + e.getMessage());
            return "redirect:" + frontendSupercutsUrl();
        }
    }

    @GetMapping("/callback")
    public String handleInstagramCallback(@RequestParam(required = false) String code,
                                           @RequestParam(required = false) String error,
                                           @RequestParam(name = "error_description", required = false) String errorDescription,
                                           @RequestParam(required = false) String state,
                                           Authentication authentication,
                                           HttpSession session,
                                           RedirectAttributes redirectAttributes) {
        if (error != null) {
            logger.warn("Instagram auth error: {} - {}", error, errorDescription);
            redirectAttributes.addFlashAttribute("error", 
                "Instagram authorization failed: " + (errorDescription != null ? errorDescription : error));
            return "redirect:" + frontendSupercutsUrl();
        }

        if (code == null || code.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "No authorization code received from Instagram");
            return "redirect:" + frontendSupercutsUrl();
        }

        // CSRF protection (Phase 1): the state returned by Instagram must
        // match the one stored in the session when the flow started. The
        // check runs before any code exchange, and the state is single-use.
        if (!stateService.validateAndConsumeState(session, state)) {
            logger.warn("Instagram callback rejected: state parameter missing or does not match the session");
            redirectAttributes.addFlashAttribute("error",
                "Instagram authorization failed: invalid state parameter. Please try connecting again.");
            return "redirect:" + frontendSupercutsUrl();
        }

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "User not found");
            return "redirect:" + frontendSupercutsUrl();
        }

        try {
            instagramService.exchangeCodeForToken(code, user);
            redirectAttributes.addFlashAttribute("success", "Successfully connected to Instagram!");
            return "redirect:" + frontendSupercutsUrl();
        } catch (Exception e) {
            logger.error("Failed to exchange Instagram code for token", e);
            redirectAttributes.addFlashAttribute("error", "Failed to connect to Instagram: " + e.getMessage());
            return "redirect:" + frontendSupercutsUrl();
        }
    }

    @PostMapping("/disconnect")
    public String disconnectInstagram(Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "User not found");
            return "redirect:" + frontendSupercutsUrl();
        }

        try {
            instagramService.disconnectUser(user);
            redirectAttributes.addFlashAttribute("success", "Instagram disconnected successfully!");
        } catch (Exception e) {
            logger.error("Failed to disconnect Instagram", e);
            redirectAttributes.addFlashAttribute("error", "Failed to disconnect Instagram: " + e.getMessage());
        }
        
        return "redirect:" + frontendSupercutsUrl();
    }

    @GetMapping("/status")
    public String instagramStatus(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("isConfigured", instagramService.isConfigured());
        // Kept Thymeleaf page: its sidebar links point at the Next.js app
        // now that the B2B Thymeleaf pages are deleted (Phase 2, WS3).
        model.addAttribute("frontendUrl", frontendUrl);
        
        if (user != null) {
            instagramService.getTokenForUser(user).ifPresent(token -> {
                model.addAttribute("isConnected", true);
                model.addAttribute("instagramUsername", token.getInstagramUsername());
                model.addAttribute("tokenExpiresAt", token.getExpiresAt());
            });
        }
        
        return "b2b/instagram-status";
    }
}
