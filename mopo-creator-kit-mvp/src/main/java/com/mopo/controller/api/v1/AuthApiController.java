package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.AuthResponse;
import com.mopo.dto.api.UserDto;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.security.JwtTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "JWT authentication and user registration")
public class AuthApiController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final long jwtExpirationMs;

    public AuthApiController(AuthenticationManager authenticationManager,
                             JwtTokenProvider jwtTokenProvider,
                             UserRepository userRepository,
                             PasswordEncoder passwordEncoder,
                             @Value("${jwt.expiration-ms}") long jwtExpirationMs) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtExpirationMs = jwtExpirationMs;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and return JWT tokens")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@RequestBody Map<String, String> request) {
        try {
            String email = request.get("email");
            if (email == null || email.isBlank()) {
                email = request.get("username");
            }
            String password = request.get("password");

            if (email == null || email.isBlank() || password == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Email and password are required"));
            }
            email = email.trim();

            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, password));

            String token = jwtTokenProvider.generateToken(authentication);
            String refreshToken = jwtTokenProvider.generateRefreshToken(authentication);

            // Use canonical email from SecurityContext (matches DB casing)
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            AuthResponse authResponse = new AuthResponse(token, refreshToken, jwtExpirationMs / 1000, UserDto.from(user));

            return ResponseEntity.ok(ApiResponse.ok(authResponse));
        } catch (AuthenticationException e) {
            return ResponseEntity.status(401)
                    .body(ApiResponse.error("Invalid email or password"));
        }
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new user and return JWT tokens")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@RequestBody Map<String, String> request) {
        try {
            String name = request.get("name");
            String email = request.get("email");
            String password = request.get("password");
            String type = request.getOrDefault("type", "b2c");
            String companyName = request.get("companyName");

            if (name == null || email == null || password == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Name, email, and password are required"));
            }
            email = email.trim();
            name = name.trim();

            if ("b2b".equals(type) && (companyName == null || companyName.trim().isEmpty())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Company name is required for studio registration"));
            }

            if (userRepository.existsByEmailIgnoreCase(email)) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("An account with this email already exists"));
            }

            UserRole role = "b2b".equals(type) ? UserRole.B2B_USER : UserRole.B2C_USER;
            User user = new User(name, email, passwordEncoder.encode(password), role, companyName);
            userRepository.save(user);

            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, password));

            String token = jwtTokenProvider.generateToken(authentication);
            String refreshToken = jwtTokenProvider.generateRefreshToken(authentication);
            AuthResponse authResponse = new AuthResponse(token, refreshToken, jwtExpirationMs / 1000, UserDto.from(user));

            return ResponseEntity.ok(ApiResponse.ok(authResponse, "Registration successful"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Registration failed: " + e.getMessage()));
        }
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh JWT token using a refresh token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(@RequestBody Map<String, String> request) {
        try {
            String refreshToken = request.get("refreshToken");
            if (refreshToken == null || !jwtTokenProvider.validateToken(refreshToken)) {
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("Invalid or expired refresh token"));
            }

            String email = jwtTokenProvider.getUsernameFromToken(refreshToken);
            User user = userRepository.findByEmail(email).orElse(null);
            if (user == null) {
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("User not found"));
            }

            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, user.getPassword()));

            String newToken = jwtTokenProvider.generateToken(authentication);
            String newRefreshToken = jwtTokenProvider.generateRefreshToken(authentication);
            AuthResponse authResponse = new AuthResponse(newToken, newRefreshToken, jwtExpirationMs / 1000, UserDto.from(user));

            return ResponseEntity.ok(ApiResponse.ok(authResponse));
        } catch (Exception e) {
            return ResponseEntity.status(401)
                    .body(ApiResponse.error("Token refresh failed"));
        }
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user info")
    public ResponseEntity<ApiResponse<UserDto>> me(Authentication authentication) {
        if (authentication == null) {
            return ResponseEntity.status(401)
                    .body(ApiResponse.error("Not authenticated"));
        }

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(401)
                    .body(ApiResponse.error("User not found"));
        }

        return ResponseEntity.ok(ApiResponse.ok(UserDto.from(user)));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout (client should discard tokens)")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> logout() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("loggedOut", true), "Logged out successfully"));
    }
}
