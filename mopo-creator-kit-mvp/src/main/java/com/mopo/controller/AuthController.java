package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.PasswordPolicy;
import com.mopo.service.RegistrationRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RegistrationRateLimiter registrationRateLimiter;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          RegistrationRateLimiter registrationRateLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.registrationRateLimiter = registrationRateLimiter;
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
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        // Same hardening as the API register (Phase 1): rate-limit first
        // (invalid attempts consume budget too, so passwords/emails cannot
        // be probed for free), then the password policy. Before Phase 2
        // this form accepted weak passwords unlimited — the bypass the
        // Phase 1 report flagged.
        if (!registrationRateLimiter.tryRegister(clientIp(request))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many registration attempts. Please try again later.");
        }

        String passwordError = PasswordPolicy.validate(password).orElse(null);
        if (passwordError != null) {
            redirectAttributes.addFlashAttribute("error", passwordError);
            return "redirect:/register?type=" + type;
        }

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

    /**
     * Client IP for rate limiting: first entry of X-Forwarded-For when behind
     * a proxy (Render), otherwise the direct remote address. Same logic as
     * AuthApiController — kept in sync deliberately, not shared, so the
     * form and API flows can diverge later.
     */
    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
