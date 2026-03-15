package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class MobileApiController {

    private final UserRepository userRepository;

    public MobileApiController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(Authentication authentication) {
        if (authentication == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        }

        return userRepository.findByEmail(authentication.getName())
            .map(user -> ResponseEntity.ok(Map.of(
                "id", user.getId(),
                "username", user.getName(),
                "email", user.getEmail(),
                "role", user.getRole().name()
            )))
            .orElse(ResponseEntity.notFound().build());
    }
}
