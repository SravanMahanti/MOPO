package com.mopo.controller;

import com.mopo.entity.ClipSuggestion;
import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.InstagramService;
import com.mopo.service.SmartSupercutService;
import com.mopo.service.SupercutService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/b2b/supercuts")
public class SupercutController {

    private static final String DEFAULT_PROCESSING_ERROR = "Video processing failed. Please check the video URL and try again.";

    private final SupercutService supercutService;
    private final SmartSupercutService smartSupercutService;
    private final InstagramService instagramService;
    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;

    public SupercutController(SupercutService supercutService,
                               SmartSupercutService smartSupercutService,
                               InstagramService instagramService,
                               PromotionRepository promotionRepository,
                               UserRepository userRepository) {
        this.supercutService = supercutService;
        this.smartSupercutService = smartSupercutService;
        this.instagramService = instagramService;
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    public String listSupercuts(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("supercuts", supercutService.findAll());
        model.addAttribute("promotions", promotionRepository.findAll());
        model.addAttribute("isInstagramConnected", user != null && instagramService.getTokenForUser(user).isPresent());
        model.addAttribute("isInstagramConfigured", instagramService.isConfigured());
        model.addAttribute("isFFmpegAvailable", supercutService.isFFmpegAvailable());
        return "b2b/supercuts";
    }

    @GetMapping("/create")
    public String createSupercutPage(@RequestParam(required = false) Long promotionId,
                                      Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotions", promotionRepository.findAll());
        model.addAttribute("selectedPromotionId", promotionId);
        model.addAttribute("isFFmpegAvailable", supercutService.isFFmpegAvailable());
        
        if (promotionId != null) {
            promotionRepository.findById(promotionId).ifPresent(p -> model.addAttribute("selectedPromotion", p));
        }
        
        return "b2b/create-supercut";
    }

    @PostMapping
    public String createSupercut(@RequestParam String title,
                                  @RequestParam String videoUrl,
                                  @RequestParam Integer startTime,
                                  @RequestParam Integer endTime,
                                  @RequestParam(required = false) Long promotionId,
                                  RedirectAttributes redirectAttributes) {
        try {
            if (startTime >= endTime) {
                redirectAttributes.addFlashAttribute("error", "Start time must be less than end time");
                return "redirect:/b2b/supercuts/create";
            }
            
            int duration = endTime - startTime;
            if (duration < 3 || duration > 90) {
                redirectAttributes.addFlashAttribute("error", "Supercut duration must be between 3-90 seconds for Instagram Reels");
                return "redirect:/b2b/supercuts/create";
            }

            Promotion promotion = null;
            if (promotionId != null) {
                promotion = promotionRepository.findById(promotionId).orElse(null);
            }

            Supercut supercut = supercutService.createSupercut(title, videoUrl, startTime, endTime, promotion);
            Supercut processedSupercut = supercutService.processSupercut(supercut.getId());
            
            addProcessingResultMessage(processedSupercut, redirectAttributes, true);
            return "redirect:/b2b/supercuts/" + processedSupercut.getId();
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to create supercut: " + e.getMessage());
            return "redirect:/b2b/supercuts/create";
        }
    }

    @GetMapping("/{id}")
    public String viewSupercut(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Optional<Supercut> supercutOpt = supercutService.findById(id);
        
        if (supercutOpt.isEmpty()) {
            return "redirect:/b2b/supercuts";
        }
        
        Supercut supercut = supercutOpt.get();
        model.addAttribute("user", user);
        model.addAttribute("supercut", supercut);
        model.addAttribute("isInstagramConnected", user != null && instagramService.getTokenForUser(user).isPresent());
        model.addAttribute("isInstagramConfigured", instagramService.isConfigured());
        model.addAttribute("canPublish", supercut.getStatus() == SupercutStatus.READY);
        
        String defaultCaption = "";
        if (supercut.getPromotion() != null) {
            defaultCaption = supercut.getPromotion().getTitle() + " - Check out our latest trailer!";
        }
        model.addAttribute("defaultCaption", defaultCaption);

        // Local FFmpeg output is a filesystem path; browsers need an HTTP URL to play video.
        String pv = supercut.getProcessedVideoUrl();
        String videoPlaybackUrl = null;
        if (pv != null && !pv.isBlank()) {
            if (pv.startsWith("http://") || pv.startsWith("https://")) {
                videoPlaybackUrl = pv;
            } else {
                videoPlaybackUrl = "/b2b/supercuts/" + supercut.getId() + "/video";
            }
        }
        model.addAttribute("videoPlaybackUrl", videoPlaybackUrl);

        return "b2b/view-supercut";
    }

    /**
     * Stream processed MP4 from server temp dir (local paths are not loadable in &lt;video src&gt;).
     */
    @GetMapping("/{id}/video")
    public ResponseEntity<Resource> streamProcessedVideo(@PathVariable Long id) {
        Resource resource = supercutService.getProcessedVideoResource(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("video/mp4"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"supercut-" + id + ".mp4\"")
                .body(resource);
    }

    @PostMapping("/{id}/publish")
    public String publishToInstagram(@PathVariable Long id,
                                      @RequestParam(required = false, defaultValue = "") String caption,
                                      Authentication authentication,
                                      RedirectAttributes redirectAttributes) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                redirectAttributes.addFlashAttribute("error", "User not found");
                return "redirect:/b2b/supercuts/" + id;
            }

            supercutService.publishToInstagram(id, user, caption);
            redirectAttributes.addFlashAttribute("success", "Successfully published to Instagram!");
            return "redirect:/b2b/supercuts/" + id;
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/b2b/supercuts/" + id;
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to publish to Instagram: " + e.getMessage());
            return "redirect:/b2b/supercuts/" + id;
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteSupercut(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            supercutService.deleteSupercut(id);
            redirectAttributes.addFlashAttribute("success", "Supercut deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to delete supercut: " + e.getMessage());
        }
        return "redirect:/b2b/supercuts";
    }

    @PostMapping("/{id}/reprocess")
    public String reprocessSupercut(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Supercut supercut = supercutService.processSupercut(id);
            addProcessingResultMessage(supercut, redirectAttributes, false);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to reprocess supercut: " + e.getMessage());
        }
        return "redirect:/b2b/supercuts/" + id;
    }

    /**
     * AI-powered video analysis endpoint — returns clip suggestions fragment via HTMX.
     * Metered per user like the API endpoint (see SmartSupercutService):
     * a capped user gets a 429 here too. This route is deleted in the
     * Thymeleaf → Next.js migration (Workstream 3); until then it must
     * not be an unmetered bypass around the API cap.
     */
    @PostMapping("/analyze")
    public String analyzeVideo(@RequestParam String videoUrl,
                                @RequestParam(required = false) Long promotionId,
                                Authentication authentication,
                                Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        List<ClipSuggestion> suggestions = smartSupercutService.analyzeAndSuggest(videoUrl, promotionId, user);
        model.addAttribute("suggestions", suggestions);
        return "b2b/fragments/clip-suggestions";
    }

    private void addProcessingResultMessage(Supercut supercut, RedirectAttributes redirectAttributes, boolean isCreation) {
        if (supercut.getStatus() == SupercutStatus.READY) {
            String successMessage = isCreation ? "Supercut created and processed successfully!" : "Supercut reprocessed successfully!";
            redirectAttributes.addFlashAttribute("success", successMessage);
        } else if (supercut.getStatus() == SupercutStatus.FAILED) {
            String errorMessage = supercut.getErrorMessage();
            if (errorMessage == null || errorMessage.isEmpty()) {
                errorMessage = DEFAULT_PROCESSING_ERROR;
            }
            if (isCreation) {
                redirectAttributes.addFlashAttribute("warning", "Supercut created but video processing failed: " + errorMessage);
            } else {
                redirectAttributes.addFlashAttribute("error", errorMessage);
            }
        } else if (isCreation) {
            redirectAttributes.addFlashAttribute("success", "Supercut created! Video is being processed.");
        }
    }
}
