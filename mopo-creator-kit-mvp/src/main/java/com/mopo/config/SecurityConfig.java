package com.mopo.config;

import com.mopo.security.JwtAuthenticationFilter;
import com.mopo.service.CustomUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final Environment environment;

    public SecurityConfig(CustomUserDetailsService userDetailsService,
                          JwtAuthenticationFilter jwtAuthenticationFilter,
                          Environment environment) {
        this.userDetailsService = userDetailsService;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.environment = environment;
    }

    /** Swagger/OpenAPI is public only on the dev profile; in prod it requires authentication. */
    private boolean isSwaggerPublic() {
        return environment.acceptsProfiles(Profiles.of("dev"));
    }

    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/**")
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            // Phase 1: single auth transport is the HttpOnly cookie, so the API chain
            // needs CSRF protection. CookieCsrfTokenRepository issues a readable
            // XSRF-TOKEN cookie; the web client sends it back as X-XSRF-TOKEN.
            // Login/register/refresh are covered too (login CSRF); the frontend
            // fetches a token first via GET /api/v1/auth/csrf.
            // The plain CsrfTokenRequestAttributeHandler (not Spring Security 6's
            // default XOR handler) is deliberate: the SPA reads the XSRF-TOKEN
            // cookie and sends that raw value back as the header. The XOR
            // handler rejects the raw cookie value (it expects the XOR-masked
            // token from /auth/csrf), which 403'd every signed-in mutation
            // (watchlist, favorite, review, lists, campaign enter) in the
            // browser. With the plain handler the cookie value is valid.
            // SameSite=None + Secure is required: the frontend
            // (mopo-mu.vercel.app) and this API (onrender.com) are cross-site,
            // so a default/Lax cookie is never sent on cross-site POSTs and
            // every sign-in 403'd. The CSRF token check itself stays enforced.
            .csrf(csrf -> csrf
                    .csrfTokenRepository(csrfTokenRepository())
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authz -> authz
                // CORS preflight must always pass
                .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                .requestMatchers("/api/v1/auth/**").permitAll()
                // Public movie discovery (B2C web/mobile without login)
                .requestMatchers(HttpMethod.GET, "/api/v1/movies").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/autocomplete").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/search").permitAll()
                .requestMatchers(new RegexRequestMatcher("^/api/v1/movies/[0-9]+$", HttpMethod.GET.name())).permitAll()
                // Public movie sub-resources (reviews, comments, similar)
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/reviews").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/comments").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/content").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/videos").permitAll()
                // IMDb small additions (Dec 4): trivia, quotes, box office, star ratings
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/trivia").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/quotes").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/box-office").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/rating").permitAll()
                // IMDb item 6: person pages (cast filmography)
                .requestMatchers(HttpMethod.GET, "/api/v1/people").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/recommendations/movies/*/similar").permitAll()
                // NOTE (Phase 0): /api/v1/analytics/dashboard, /api/v1/analytics/movies/search,
                // /api/v1/gamification/stats, /api/v1/social/watchlist|favorites|my-activity and
                // /api/v1/notifications are user-specific and now require authentication.
                // They fall through to the authenticated() catch-all below.
                // Film Health Score — public read for movie detail pages
                .requestMatchers(HttpMethod.GET, "/api/v1/film-health/**").permitAll()
                // Studio Bridge — public fan-facing posts and signal counts
                .requestMatchers(HttpMethod.GET, "/api/v1/studio-bridge/fan/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/studio-bridge/signals/movie/**").permitAll()
                // B2C public reads (controllers accept null Authentication)
                .requestMatchers(HttpMethod.GET, "/api/v1/community/polls").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/community/discussions").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/community/theories").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/gamification/leaderboard").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/gamification/rewards").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/campaigns", "/api/v1/campaigns/**").permitAll()
                // Public promotions feed (newest promotions across studios)
                .requestMatchers(HttpMethod.GET, "/api/v1/promotions/public").permitAll()
                // Public live events (streams, in-person events, premieres)
                .requestMatchers(HttpMethod.GET, "/api/v1/live-events", "/api/v1/live-events/**").permitAll()
                // Public weekly OTT releases (anonymous page /ott-releases; must never bounce to login)
                .requestMatchers(HttpMethod.GET, "/api/v1/ott-releases").permitAll()
                // Verified-actor magic-link posting page (token-authenticated, no login)
                .requestMatchers("/api/v1/actor-post").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/lists/trending").permitAll()
                // B2C social — feed is public; watchlist/favorites/my-activity require auth (Phase 0)
                .requestMatchers(HttpMethod.GET, "/api/v1/social/feed").permitAll()
                // Notifications require auth (Phase 0) — see the authenticated() catch-all below
                .requestMatchers("/api/**").authenticated()
            )
            .exceptionHandling(ex -> ex
                    .authenticationEntryPoint((request, response, authException) -> {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write("{\"success\":false,\"error\":\"Unauthorized\"}");
                    })
                    .accessDeniedHandler((request, response, accessDeniedException) -> {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write("{\"success\":false,\"error\":\"Forbidden\"}");
                    }))
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain webSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .ignoringRequestMatchers(
                    new AntPathRequestMatcher("/webhooks/**"),
                    new AntPathRequestMatcher("/login")
                )
            )
            .authorizeHttpRequests(authz -> {
                authz.requestMatchers("/", "/css/**", "/img/**", "/js/**", "/login/**", "/register/**").permitAll();
                // /error must be public: an unmapped /api/** request forwards to
                // /error, and if /error requires session auth the web chain
                // redirects it to /login — so API clients saw a 302 to /login
                // instead of a 404 JSON for a missing endpoint.
                authz.requestMatchers("/error").permitAll();
                authz.requestMatchers("/webhooks/**").permitAll();
                // Actuator health/info are public so the platform health check works;
                // every other actuator endpoint requires authentication.
                authz.requestMatchers("/actuator/health", "/actuator/info").permitAll();
                // Swagger/OpenAPI: public on dev only; authenticated in every other profile.
                if (isSwaggerPublic()) {
                    authz.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                } else {
                    authz.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").authenticated();
                }
                authz.requestMatchers("/admin/**").hasRole("ADMIN");
                authz.requestMatchers("/b2b/**").hasRole("B2B_USER");
                authz.requestMatchers("/b2c/**").hasRole("B2C_USER");
                authz.anyRequest().authenticated();
            })
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(authenticationSuccessHandler())
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            );

        return http.build();
    }

    /** XSRF-TOKEN cookie must travel cross-site (Vercel frontend -> Render API). */
    private CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("None").secure(true));
        return repository;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(
                "http://localhost:3000",
                "http://localhost:8081",
                "http://localhost:8000",
                "https://app.mopo.com",
                "https://mopo.com",
                "https://mopo-mu.vercel.app"
        ));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler() {
        // Phase 2, WS3: the B2B Thymeleaf pages are deleted, so a B2B (or
        // ADMIN) form login now lands on the Next.js app instead of the
        // deleted /b2b/dashboard. B2C still has its Thymeleaf dashboard,
        // so B2C users keep the in-app redirect. The frontend URL is
        // configurable (mopo.web.frontend-url) for local dev.
        String frontendUrl = environment.getProperty("mopo.web.frontend-url", "https://app.mopo.com");
        return (request, response, authentication) -> {
            var authorities = authentication.getAuthorities();
            String redirectUrl = "/";

            for (var authority : authorities) {
                if (authority.getAuthority().equals("ROLE_ADMIN")) {
                    redirectUrl = frontendUrl + "/b2b/dashboard";
                    break;
                } else if (authority.getAuthority().equals("ROLE_B2B_USER")) {
                    redirectUrl = frontendUrl + "/b2b/dashboard";
                    break;
                } else if (authority.getAuthority().equals("ROLE_B2C_USER")) {
                    redirectUrl = "/b2c/dashboard";
                    break;
                }
            }

            response.sendRedirect(redirectUrl);
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
