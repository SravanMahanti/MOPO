package com.mopo.controller.api.v1;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.AuthResponse;
import com.mopo.dto.api.UserDto;
import com.mopo.entity.RefreshToken;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.security.JwtTokenProvider;
import com.mopo.service.EmailVerificationService;
import com.mopo.service.PasswordPolicy;
import com.mopo.service.RefreshTokenService;
import com.mopo.service.RegistrationRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "JWT authentication and user registration")
public class AuthApiController {

    private static final Logger log = LoggerFactory.getLogger(AuthApiController.class);
    private static final String GOOGLE_TOKENINFO_BASE = "https://oauth2.googleapis.com/tokeninfo";

    /** Phase 1 single auth transport: HttpOnly SameSite=None; Secure cookies
     * (frontend and API are cross-site: Vercel -> Render, so Lax cookies
     * would never be sent). No Bearer tokens. */
    public static final String ACCESS_COOKIE = "mopo_token";
    public static final String REFRESH_COOKIE = "mopo_refresh";
    /** Refresh cookie is only sent to the auth endpoints that need it, not every API call. */
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final long jwtExpirationMs;
    private final long refreshExpirationMs;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    /** Must match the OAuth 2.0 Web client ID used by the frontend (JWT aud claim). Empty = skip check (dev only). */
    private final String googleWebClientId;
    private final RegistrationRateLimiter registrationRateLimiter;
    private final EmailVerificationService emailVerificationService;

    public AuthApiController(AuthenticationManager authenticationManager,
                             JwtTokenProvider jwtTokenProvider,
                             RefreshTokenService refreshTokenService,
                             UserRepository userRepository,
                             PasswordEncoder passwordEncoder,
                             @Value("${jwt.expiration-ms}") long jwtExpirationMs,
                             @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs,
                             RestTemplate restTemplate,
                             ObjectMapper objectMapper,
                             Environment environment,
                             @Value("${google.web-client-id:}") String googleWebClientId,
                             RegistrationRateLimiter registrationRateLimiter,
                             EmailVerificationService emailVerificationService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtExpirationMs = jwtExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.googleWebClientId = googleWebClientId;
        this.registrationRateLimiter = registrationRateLimiter;
        this.emailVerificationService = emailVerificationService;
    }

    /**
     * Issue a fresh access + refresh pair for an already-authenticated user.
     * Tokens travel ONLY in HttpOnly SameSite=None; Secure cookies (cross-site frontend) — the JSON body carries
     * no tokens (expiresIn + user only), so JS/XSS can never read them. The refresh
     * token is also recorded server-side (by jti) so logout/rotation can revoke it.
     * Works for Google users too: no password is involved.
     */
    private ResponseEntity<ApiResponse<AuthResponse>> issueTokens(User user, Authentication authentication,
                                                                  String message) {
        String token = jwtTokenProvider.generateToken(authentication);
        String refreshToken = jwtTokenProvider.generateRefreshToken(authentication);
        refreshTokenService.issue(user, refreshToken);
        AuthResponse authResponse = new AuthResponse(null, null, jwtExpirationMs / 1000, UserDto.from(user));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, accessCookie(token).toString())
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refreshToken).toString())
                .body(message == null ? ApiResponse.ok(authResponse) : ApiResponse.ok(authResponse, message));
    }

    private ResponseCookie accessCookie(String token) {
        return ResponseCookie.from(ACCESS_COOKIE, token)
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path("/")
                .maxAge(jwtExpirationMs / 1000)
                .build();
    }

    private ResponseCookie refreshCookie(String token) {
        return ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(refreshExpirationMs / 1000)
                .build();
    }

    private ResponseCookie clearCookie(String name, String path) {
        return ResponseCookie.from(name, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path(path)
                .maxAge(0)
                .build();
    }

    // Cookies are always Secure: SameSite=None requires it, and browsers
    // treat http://localhost as a secure context for local dev.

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

            // Use canonical email from SecurityContext (matches DB casing)
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            return issueTokens(user, authentication, null);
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
            // The account still receives auth cookies immediately with
            // emailVerified=false; gating login on verification is an open
            // product decision, not imposed here.
            try {
                emailVerificationService.createTokenAndSend(user);
            } catch (Exception e) {
                log.warn("Failed to issue verification email for {}: {}", email, e.getMessage());
            }

            // BR-7 hardening: if sign-in fails right after the account row is
            // created, remove the row so the email is not squatted (a created
            // account that can never log in). The CSRF filter denies before
            // the controller runs, so a CSRF 403 can never create a row — but
            // a post-save auth failure must not leave a half-registered user.
            Authentication authentication;
            try {
                authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(email, password));
            } catch (AuthenticationException e) {
                try {
                    userRepository.delete(user);
                } catch (Exception deleteEx) {
                    log.warn("Failed to roll back just-created user {} after failed post-registration sign-in: {}",
                            email, deleteEx.getMessage());
                }
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("Registration failed: could not sign in with the new account"));
            }

            return issueTokens(user, authentication,
                    "Registration successful. Please check your email to verify your account.");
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
    @Operation(summary = "Refresh JWT tokens using the refresh-token cookie (rotates the refresh token)")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        // No re-authentication against the stored password hash (the old code did
        // exactly that and could never work — and Google users have no password
        // at all). The refresh token itself is the credential: it must be a
        // well-formed refresh-type JWT whose jti still has a live server-side
        // record (not revoked, not expired).
        if (refreshToken == null || refreshToken.isBlank()
                || !jwtTokenProvider.validateToken(refreshToken)
                || !jwtTokenProvider.isRefreshToken(refreshToken)) {
            return ResponseEntity.status(401)
                    .header(HttpHeaders.SET_COOKIE, clearCookie(ACCESS_COOKIE, "/").toString())
                    .header(HttpHeaders.SET_COOKIE, clearCookie(REFRESH_COOKIE, REFRESH_COOKIE_PATH).toString())
                    .body(ApiResponse.error("Invalid or expired refresh token"));
        }

        RefreshToken record = refreshTokenService.findUsable(refreshToken).orElse(null);
        if (record == null) {
            return ResponseEntity.status(401)
                    .header(HttpHeaders.SET_COOKIE, clearCookie(ACCESS_COOKIE, "/").toString())
                    .header(HttpHeaders.SET_COOKIE, clearCookie(REFRESH_COOKIE, REFRESH_COOKIE_PATH).toString())
                    .body(ApiResponse.error("Invalid or expired refresh token"));
        }

        User user = record.getUser();
        // Rotation: the presented refresh token is revoked before a new pair is
        // issued, so a stolen refresh token is usable at most once.
        refreshTokenService.revoke(refreshToken);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                user.getEmail(), null,
                java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_" + user.getRole().name())));
        return issueTokens(user, authentication, null);
    }

    @GetMapping("/csrf")
    @Operation(summary = "Get the CSRF token the web client sends back as X-XSRF-TOKEN")
    public ResponseEntity<ApiResponse<Map<String, String>>> csrf(HttpServletRequest request) {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute("_csrf");
        if (csrfToken == null) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("CSRF token not available"));
        }
        return ResponseEntity.ok(ApiResponse.ok(Map.of("csrfToken", csrfToken.getToken())));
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
    @Operation(summary = "Logout — revokes the refresh token server-side and clears both auth cookies")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        // Revoking the server-side record is what actually ends the session:
        // without it a stolen refresh token would stay valid for 7 days.
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenService.revoke(refreshToken);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie(ACCESS_COOKIE, "/").toString())
                .header(HttpHeaders.SET_COOKIE, clearCookie(REFRESH_COOKIE, REFRESH_COOKIE_PATH).toString())
                .body(ApiResponse.ok(Map.of("loggedOut", true), "Logged out successfully"));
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
            // Use a custom authentication token since password is null for OAuth users.
            // JwtTokenProvider handles a String principal (no UserDetails cast), and
            // issuing tokens here needs no password — refresh works the same way.
            Authentication authentication = new GoogleOAuthToken(email, user.getId());

            return issueTokens(user, authentication, "Google authentication successful");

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
                    // Diagnostic (no token values logged): whether the received
                    // token looks like a JWT (2 dots) and which fields tokeninfo
                    // returned, so a future mismatch is diagnosable.
                    boolean tokenLooksLikeJwt = idToken != null
                            && idToken.chars().filter(c -> c == '.').count() == 2;
                    java.util.List<String> tokeninfoKeys = new java.util.ArrayList<>();
                    node.fieldNames().forEachRemaining(tokeninfoKeys::add);
                    log.warn("Google ID token aud does not match configured google.web-client-id: token aud={} configured={} azp={} tokenLooksLikeJwt={} tokeninfoKeys={}", aud, googleWebClientId, node.path("azp").asText(""), tokenLooksLikeJwt, tokeninfoKeys);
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
