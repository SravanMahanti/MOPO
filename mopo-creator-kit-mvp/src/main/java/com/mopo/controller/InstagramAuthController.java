package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.InstagramService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    public InstagramAuthController(InstagramService instagramService, UserRepository userRepository) {
        this.instagramService = instagramService;
        this.userRepository = userRepository;
    }

    @GetMapping("/connect")
    public String initiateInstagramAuth(Authentication authentication, RedirectAttributes redirectAttributes) {
        if (!instagramService.isConfigured()) {
            redirectAttributes.addFlashAttribute("error", 
                "Instagram integration is not configured. Please contact your administrator.");
            return "redirect:/b2b/supercuts";
        }
        
        try {
            String authUrl = instagramService.getAuthorizationUrl();
            return "redirect:" + authUrl;
        } catch (Exception e) {
            logger.error("Failed to initiate Instagram auth", e);
            redirectAttributes.addFlashAttribute("error", "Failed to connect to Instagram: " + e.getMessage());
            return "redirect:/b2b/supercuts";
        }
    }

    @GetMapping("/callback")
    public String handleInstagramCallback(@RequestParam(required = false) String code,
                                           @RequestParam(required = false) String error,
                                           @RequestParam(name = "error_description", required = false) String errorDescription,
                                           Authentication authentication,
                                           RedirectAttributes redirectAttributes) {
        if (error != null) {
            logger.warn("Instagram auth error: {} - {}", error, errorDescription);
            redirectAttributes.addFlashAttribute("error", 
                "Instagram authorization failed: " + (errorDescription != null ? errorDescription : error));
            return "redirect:/b2b/supercuts";
        }

        if (code == null || code.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "No authorization code received from Instagram");
            return "redirect:/b2b/supercuts";
        }

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "User not found");
            return "redirect:/b2b/supercuts";
        }

        try {
            instagramService.exchangeCodeForToken(code, user);
            redirectAttributes.addFlashAttribute("success", "Successfully connected to Instagram!");
            return "redirect:/b2b/supercuts";
        } catch (Exception e) {
            logger.error("Failed to exchange Instagram code for token", e);
            redirectAttributes.addFlashAttribute("error", "Failed to connect to Instagram: " + e.getMessage());
            return "redirect:/b2b/supercuts";
        }
    }

    @PostMapping("/disconnect")
    public String disconnectInstagram(Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "User not found");
            return "redirect:/b2b/supercuts";
        }

        try {
            instagramService.disconnectUser(user);
            redirectAttributes.addFlashAttribute("success", "Instagram disconnected successfully!");
        } catch (Exception e) {
            logger.error("Failed to disconnect Instagram", e);
            redirectAttributes.addFlashAttribute("error", "Failed to disconnect Instagram: " + e.getMessage());
        }
        
        return "redirect:/b2b/supercuts";
    }

    @GetMapping("/status")
    public String instagramStatus(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("isConfigured", instagramService.isConfigured());
        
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
