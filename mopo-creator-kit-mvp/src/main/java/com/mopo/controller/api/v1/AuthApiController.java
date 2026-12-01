package com.mopo.controller.api.v1;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.AuthResponse;
import com.mopo.dto.api.UserDto;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.security.JwtTokenProvider;
import com.mopo.service.EmailVerificationService;
import com.mopo.service.PasswordPolicy;
import com.mopo.service.RegistrationRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "JWT authentication and user registration")
public class AuthApiController {

    private static final Logger log = LoggerFactory.getLogger(AuthApiController.class);
    private static final String GOOGLE_TOKENINFO_BASE = "https://www.googleapis.com/oauth2/v1/tokeninfo";

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final long jwtExpirationMs;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    /** Must match the OAuth 2.0 Web client ID used by the frontend (JWT aud claim). Empty = skip check (dev only). */
    private final String googleWebClientId;
    private final RegistrationRateLimiter registrationRateLimiter;
    private final EmailVerificationService emailVerificationService;

    public AuthApiController(AuthenticationManager authenticationManager,
                             JwtTokenProvider jwtTokenProvider,
                             UserRepository userRepository,
                             PasswordEncoder passwordEncoder,
                             @Value("${jwt.expiration-ms}") long jwtExpirationMs,
                             RestTemplate restTemplate,
                             ObjectMapper objectMapper,
                             @Value("${google.web-client-id:}") String googleWebClientId,
                             RegistrationRateLimiter registrationRateLimiter,
                             EmailVerificationService emailVerificationService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtExpirationMs = jwtExpirationMs;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.googleWebClientId = googleWebClientId;
        this.registrationRateLimiter = registrationRateLimiter;
        this.emailVerificationService = emailVerificationService;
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
    public ResponseEntity<ApiResponse<AuthResponse>> register(@RequestBody Map<String, String> request,
                                                              HttpServletRequest httpRequest) {
        try {
            // Rate limiting is checked first: every attempt consumes budget,
            // valid or not, so the endpoint cannot be probed for free.
            String clientIp = clientIp(httpRequest);
            if (!registrationRateLimiter.tryRegister(clientIp)) {
                return ResponseEntity.status(429)
                        .body(ApiResponse.error("Too many registration attempts. Please try again later."));
            }

            String name = request.get("name");
            String email = request.get("email");
            String password = request.get("password");
            // Accept B2B/b2b/studio and B2C/b2c/fan (frontend sends B2B/B2C from toggles)
            String typeRaw = request.getOrDefault("type", "b2c");
            String type = typeRaw == null ? "b2c" : typeRaw.trim().toLowerCase();
            if ("studio".equals(type)) {
                type = "b2b";
            } else if ("fan".equals(type)) {
                type = "b2c";
            }
            String companyName = request.get("companyName");

            if (name == null || email == null || password == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Name, email, and password are required"));
            }
            email = email.trim();
            name = name.trim();

            // Server-side password rules (Phase 1). The message states the rules.
            String passwordError = PasswordPolicy.validate(password).orElse(null);
            if (passwordError != null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(passwordError));
            }

            boolean isB2b = "b2b".equals(type);
            if (isB2b && (companyName == null || companyName.trim().isEmpty())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Company name is required for studio registration"));
            }

            if (userRepository.existsByEmailIgnoreCase(email)) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("An account with this email already exists"));
            }

            UserRole role = isB2b ? UserRole.B2B_USER : UserRole.B2C_USER;
            User user = new User(name, email, passwordEncoder.encode(password), role, companyName);
            userRepository.save(user);

            // Email verification (Phase 1): issue a token and ask the sender
            // to deliver it. The sender is currently a logging stub — no mail
            // provider is configured yet (see VerificationEmailSender).
            // The account still receives JWTs immediately with
            // emailVerified=false; gating login on verification is an open
            // product decision, not imposed here.
            try {
                emailVerificationService.createTokenAndSend(user);
            } catch (Exception e) {
                log.warn("Failed to issue verification email for {}: {}", email, e.getMessage());
            }

            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, password));

            String token = jwtTokenProvider.generateToken(authentication);
            String refreshToken = jwtTokenProvider.generateRefreshToken(authentication);
            AuthResponse authResponse = new AuthResponse(token, refreshToken, jwtExpirationMs / 1000, UserDto.from(user));

            return ResponseEntity.ok(ApiResponse.ok(authResponse,
                    "Registration successful. Please check your email to verify your account."));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Registration failed: " + e.getMessage()));
        }
    }

    @GetMapping("/verify-email")
    @Operation(summary = "Verify a user's email address with the token from the verification email")
    public ResponseEntity<ApiResponse<UserDto>> verifyEmail(@RequestParam String token) {
        Optional<User> verified = emailVerificationService.verifyToken(token);
        if (verified.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Invalid or expired verification token"));
        }
        return ResponseEntity.ok(ApiResponse.ok(UserDto.from(verified.get()), "Email verified successfully"));
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Re-send the email-verification link (always succeeds, to avoid revealing whether an email is registered)")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> resendVerification(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        if (email != null && !email.isBlank()) {
            userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
                if (!user.isEmailVerified()) {
                    try {
                        emailVerificationService.createTokenAndSend(user);
                    } catch (Exception e) {
                        log.warn("Failed to re-send verification email for {}: {}", email, e.getMessage());
                    }
                }
            });
        }
        return ResponseEntity.ok(ApiResponse.ok(Map.of("sent", true),
                "If an unverified account exists for that email, a verification link has been sent."));
    }

    /**
     * Client IP for rate limiting: first entry of X-Forwarded-For when behind
     * a proxy (Render), otherwise the direct remote address.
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

    @PostMapping("/google")
    @Operation(summary = "Authenticate with Google OAuth2 ID token")
    public ResponseEntity<ApiResponse<AuthResponse>> googleAuth(@RequestBody GoogleTokenRequest request) {
        try {
            if (request.getIdToken() == null || request.getIdToken().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("INVALID_TOKEN", "ID token is required"));
            }

            // Verify Google ID token server-side
            GoogleTokenInfo tokenInfo = verifyGoogleToken(request.getIdToken());
            if (tokenInfo == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("INVALID_TOKEN", "Google ID token verification failed"));
            }

            String email = tokenInfo.getEmail();
            String name = tokenInfo.getName();

            // Find or create user
            Optional<User> existingUser = userRepository.findByEmail(email);
            User user;

            if (existingUser.isPresent()) {
                user = existingUser.get();
                // Link Google provider if not already linked
                if (user.getProvider() == null) {
                    user.setProvider("GOOGLE");
                    user.setProviderId(tokenInfo.getSub());
                    if (tokenInfo.isVerified()) {
                        user.setEmailVerified(true);
                    }
                    userRepository.save(user);
                }
            } else {
                // Create new user from Google data
                user = new User(name, email, null, UserRole.B2C_USER);
                user.setProvider("GOOGLE");
                user.setProviderId(tokenInfo.getSub());
                // Google already verified this address (verified_email=true).
                user.setEmailVerified(tokenInfo.isVerified());
                userRepository.save(user);
                log.info("Created new user via Google OAuth: {}", email);
            }

            // Generate JWT tokens
            // Use a custom authentication token since password is null for OAuth users
            Authentication authentication = new GoogleOAuthToken(email, user.getId());

            String token = jwtTokenProvider.generateToken(authentication);
            String refreshToken = jwtTokenProvider.generateRefreshToken(authentication);
            AuthResponse authResponse = new AuthResponse(token, refreshToken, jwtExpirationMs / 1000, UserDto.from(user));

            return ResponseEntity.ok(ApiResponse.ok(authResponse, "Google authentication successful"));

        } catch (Exception e) {
            log.error("Google authentication failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("AUTH_FAILED", "Google authentication failed: " + e.getMessage()));
        }
    }

    /**
     * Verify Google ID token with Google's API.
     */
    private GoogleTokenInfo verifyGoogleToken(String idToken) {
        try {
            String url = UriComponentsBuilder.fromHttpUrl(GOOGLE_TOKENINFO_BASE)
                    .queryParam("id_token", idToken)
                    .build(true)
                    .toUriString();
            String response = restTemplate.getForObject(url, String.class);

            if (response == null) {
                return null;
            }

            JsonNode node = objectMapper.readTree(response);

            if (node.has("error")) {
                log.warn("Google token verification error: {}", node.path("error_description").asText("unknown"));
                return null;
            }

            if (googleWebClientId != null && !googleWebClientId.isBlank()) {
                String aud = node.path("aud").asText("");
                if (!googleWebClientId.equals(aud)) {
                    log.warn("Google ID token aud does not match configured google.web-client-id");
                    return null;
                }
            }

            GoogleTokenInfo info = new GoogleTokenInfo();
            // tokeninfo returns user_id (legacy) or sub depending on token type
            String sub = node.path("sub").asText(null);
            if (sub == null || sub.isBlank()) {
                sub = node.path("user_id").asText("");
            }
            info.setSub(sub);
            info.setEmail(node.path("email").asText());
            info.setName(node.path("name").asText());
            info.setVerified(node.path("verified_email").asBoolean(false));

            if (info.getEmail() == null || info.getEmail().isBlank()) {
                return null;
            }

            return info;
        } catch (Exception e) {
            log.error("Failed to verify Google token: {}", e.getMessage());
            return null;
        }
    }

    // --- DTOs ---

    public static class GoogleTokenRequest {
        @JsonProperty("idToken")
        @JsonAlias({"token", "credential"})
        private String idToken;

        public String getIdToken() { return idToken; }
        public void setIdToken(String idToken) { this.idToken = idToken; }
    }

    public static class GoogleTokenInfo {
        private String sub;
        private String email;
        private String name;
        private boolean verified;

        public String getSub() { return sub; }
        public void setSub(String sub) { this.sub = sub; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public boolean isVerified() { return verified; }
        public void setVerified(boolean verified) { this.verified = verified; }
    }

    /**
     * Minimal Authentication token for OAuth users without passwords.
     */
    public static class GoogleOAuthToken implements Authentication {
        private final String username;
        private final Long userId;
        private boolean authenticated = true;

        public GoogleOAuthToken(String username, Long userId) {
            this.username = username;
            this.userId = userId;
        }

        @Override
        public String getName() { return username; }

        @Override
        public Object getPrincipal() { return username; }

        @Override
        public Object getCredentials() { return null; }

        @Override
        public Object getDetails() { return userId; }

        @Override
        public boolean isAuthenticated() { return authenticated; }

        @Override
        public void setAuthenticated(boolean isAuthenticated) throws IllegalArgumentException {
            this.authenticated = isAuthenticated;
        }

        @Override
        public java.util.Collection<? extends org.springframework.security.core.GrantedAuthority> getAuthorities() {
            return java.util.Collections.emptyList();
        }
    }
}
