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
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.Optional;

@Controller
@RequestMapping("/b2c")
public class B2CController {

    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;

    public B2CController(PromotionRepository promotionRepository, UserRepository userRepository) {
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotions", promotionRepository.findAll());
        return "b2c/dashboard";
    }

    @GetMapping("/promotions/{id}")
    public String viewPromotion(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Promotion> promotion = promotionRepository.findById(id);
        if (promotion.isEmpty()) {
            return "redirect:/b2c/dashboard";
        }
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotion", promotion.get());
        return "b2c/promotion-details";
    }
}
