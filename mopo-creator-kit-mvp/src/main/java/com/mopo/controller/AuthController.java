package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String type, Model model) {
        model.addAttribute("type", type != null ? type : "b2c");
        return "login";
    }

    @GetMapping("/login/b2b")
    public String b2bLoginPage(Model model) {
        model.addAttribute("type", "b2b");
        return "login";
    }

    @GetMapping("/login/b2c")
    public String b2cLoginPage(Model model) {
        model.addAttribute("type", "b2c");
        return "login";
    }

    @GetMapping("/register")
    public String registerPage(@RequestParam(required = false) String type, Model model) {
        model.addAttribute("type", type != null ? type : "b2c");
        return "register";
    }

    @GetMapping("/register/b2b")
    public String b2bRegisterPage(Model model) {
        model.addAttribute("type", "b2b");
        return "register";
    }

    @GetMapping("/register/b2c")
    public String b2cRegisterPage(Model model) {
        model.addAttribute("type", "b2c");
        return "register";
    }

    @PostMapping("/register")
    public String register(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String type,
            @RequestParam(required = false) String companyName,
            RedirectAttributes redirectAttributes) {
        
        // Validate B2B users must provide company name
        if ("b2b".equals(type) && (companyName == null || companyName.trim().isEmpty())) {
            redirectAttributes.addFlashAttribute("error", "Company name is required for studio registration");
            return "redirect:/register?type=" + type;
        }

        if (userRepository.existsByEmail(email)) {
            redirectAttributes.addFlashAttribute("error", "Registration failed. Please try again or contact support.");
            return "redirect:/register?type=" + type;
        }

        UserRole role = "b2b".equals(type) ? UserRole.B2B_USER : UserRole.B2C_USER;
        User user = new User(name, email, passwordEncoder.encode(password), role, companyName);
        userRepository.save(user);

        redirectAttributes.addFlashAttribute("success", "Registration successful! Please login.");
        return "redirect:/login?type=" + type;
    }
}
