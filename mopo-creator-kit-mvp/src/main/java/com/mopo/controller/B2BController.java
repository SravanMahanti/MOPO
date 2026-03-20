package com.mopo.controller;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.repository.FanActivityRepository;
import com.mopo.repository.FanCommentRepository;
import com.mopo.repository.PromotionRepository;
import com.mopo.service.TenantService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/b2b")
public class B2BController {

    private final PromotionRepository promotionRepository;
    private final TenantService tenantService;
    private final FanActivityRepository fanActivityRepository;
    private final FanCommentRepository fanCommentRepository;

    public B2BController(PromotionRepository promotionRepository,
                          TenantService tenantService,
                          FanActivityRepository fanActivityRepository,
                          FanCommentRepository fanCommentRepository) {
        this.promotionRepository = promotionRepository;
        this.tenantService = tenantService;
        this.fanActivityRepository = fanActivityRepository;
        this.fanCommentRepository = fanCommentRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = tenantService.resolveUser(authentication);
        model.addAttribute("user", user);

        List<Promotion> promotions = promotionRepository.findByOwnerId(user.getId());
        model.addAttribute("promotions", promotions);
        model.addAttribute("totalPromotions", promotions.size());

        long totalViews = promotionRepository.sumViewCountsByOwnerId(user.getId());
        model.addAttribute("totalViews", totalViews);

        long totalEngagements = fanActivityRepository.countPromotionEngagements();
        double engagementRate = totalViews > 0
                ? Math.round((double) totalEngagements / totalViews * 1000.0) / 10.0
                : 0.0;
        model.addAttribute("engagementRate", engagementRate);

        return "b2b/dashboard";
    }

    @PostMapping("/promotions")
    public String createPromotion(
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(required = false) String videoUrl,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        User owner = tenantService.resolveUser(authentication);
        Promotion promotion = new Promotion(title, description, imageUrl, videoUrl);
        promotion.setOwner(owner);
        promotionRepository.save(promotion);
        redirectAttributes.addFlashAttribute("success", "Promotion created successfully!");
        return "redirect:/b2b/dashboard";
    }

    @PostMapping("/promotions/{id}/delete")
    public String deletePromotion(@PathVariable Long id, Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        User owner = tenantService.resolveUser(authentication);
        Optional<Promotion> promotion = promotionRepository.findByIdAndOwnerId(id, owner.getId());
        if (promotion.isPresent()) {
            promotionRepository.delete(promotion.get());
            redirectAttributes.addFlashAttribute("success", "Promotion deleted successfully!");
        }
        return "redirect:/b2b/dashboard";
    }

    @GetMapping("/promotions/{id}/edit")
    public String editPromotionPage(@PathVariable Long id, Authentication authentication, Model model) {
        User owner = tenantService.resolveUser(authentication);
        Optional<Promotion> promotion = promotionRepository.findByIdAndOwnerId(id, owner.getId());
        if (promotion.isEmpty()) {
            return "redirect:/b2b/dashboard";
        }
        model.addAttribute("promotion", promotion.get());
        return "b2b/edit-promotion";
    }

    @PostMapping("/promotions/{id}/edit")
    public String updatePromotion(
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(required = false) String videoUrl,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        User owner = tenantService.resolveUser(authentication);
        Optional<Promotion> optPromotion = promotionRepository.findByIdAndOwnerId(id, owner.getId());
        if (optPromotion.isPresent()) {
            Promotion promotion = optPromotion.get();
            promotion.setTitle(title);
            promotion.setDescription(description);
            promotion.setImageUrl(imageUrl);
            promotion.setVideoUrl(videoUrl);
            promotionRepository.save(promotion);
            redirectAttributes.addFlashAttribute("success", "Promotion updated successfully!");
        }
        return "redirect:/b2b/dashboard";
    }

    @GetMapping("/release-timing")
    public String releaseTimingPage(Authentication authentication, Model model) {
        User user = tenantService.resolveUser(authentication);
        model.addAttribute("user", user);
        return "b2b/release-timing";
    }

    @GetMapping("/audience-dna")
    public String audienceDnaPage(Authentication authentication, Model model) {
        User user = tenantService.resolveUser(authentication);
        model.addAttribute("user", user);
        return "b2b/audience-dna";
    }

    @GetMapping("/marketing-brief")
    public String marketingBriefPage(Authentication authentication, Model model) {
        User user = tenantService.resolveUser(authentication);
        model.addAttribute("user", user);
        return "b2b/marketing-brief";
    }
}
