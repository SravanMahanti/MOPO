package com.mopo.controller;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

@Controller
@RequestMapping("/b2b")
public class B2BController {

    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;

    public B2BController(PromotionRepository promotionRepository, UserRepository userRepository) {
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotions", promotionRepository.findAll());
        model.addAttribute("totalPromotions", promotionRepository.count());
        return "b2b/dashboard";
    }

    @PostMapping("/promotions")
    public String createPromotion(
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(required = false) String videoUrl,
            RedirectAttributes redirectAttributes) {
        
        Promotion promotion = new Promotion(title, description, imageUrl, videoUrl);
        promotionRepository.save(promotion);
        redirectAttributes.addFlashAttribute("success", "Promotion created successfully!");
        return "redirect:/b2b/dashboard";
    }

    @PostMapping("/promotions/{id}/delete")
    public String deletePromotion(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        promotionRepository.deleteById(id);
        redirectAttributes.addFlashAttribute("success", "Promotion deleted successfully!");
        return "redirect:/b2b/dashboard";
    }

    @GetMapping("/promotions/{id}/edit")
    public String editPromotionPage(@PathVariable Long id, Model model) {
        Optional<Promotion> promotion = promotionRepository.findById(id);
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
            RedirectAttributes redirectAttributes) {
        
        Optional<Promotion> optPromotion = promotionRepository.findById(id);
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
}
