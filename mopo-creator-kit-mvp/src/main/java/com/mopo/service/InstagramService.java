package com.mopo.service;

import com.mopo.config.InstagramConfig;
import com.mopo.entity.InstagramToken;
import com.mopo.entity.User;
import com.mopo.repository.InstagramTokenRepository;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Service
public class InstagramService {

    private final InstagramConfig instagramConfig;
    private final InstagramTokenRepository instagramTokenRepository;
    private final RestTemplate restTemplate;

    public InstagramService(InstagramConfig instagramConfig, InstagramTokenRepository instagramTokenRepository) {
        this.instagramConfig = instagramConfig;
        this.instagramTokenRepository = instagramTokenRepository;
        this.restTemplate = new RestTemplate();
    }

    public String getAuthorizationUrl() {
        if (!instagramConfig.isConfigured()) {
            throw new IllegalStateException("Instagram API is not configured");
        }
        
        return String.format("%s?client_id=%s&redirect_uri=%s&scope=%s&response_type=code",
            instagramConfig.getAuthorizationUrl(),
            instagramConfig.getClientId(),
            instagramConfig.getRedirectUri(),
            "instagram_business_basic,instagram_business_content_publish");
    }

    @Transactional
    public InstagramToken exchangeCodeForToken(String code, User user) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("client_id", instagramConfig.getClientId());
        params.add("client_secret", instagramConfig.getClientSecret());
        params.add("grant_type", "authorization_code");
        params.add("redirect_uri", instagramConfig.getRedirectUri());
        params.add("code", code);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.postForObject(
            instagramConfig.getTokenUrl(),
            request,
            Map.class
        );

        if (response == null || !response.containsKey("access_token")) {
            throw new RuntimeException("Failed to exchange code for token");
        }

        String accessToken = (String) response.get("access_token");
        String userId = String.valueOf(response.get("user_id"));

        // Get long-lived token
        String longLivedToken = exchangeForLongLivedToken(accessToken);
        
        // Get user profile
        String username = getUserProfile(longLivedToken, userId);

        // Delete existing token if any
        instagramTokenRepository.findByUser(user).ifPresent(instagramTokenRepository::delete);

        // Create new token (long-lived tokens are valid for 60 days)
        InstagramToken token = new InstagramToken(
            longLivedToken,
            userId,
            username,
            user,
            LocalDateTime.now().plusDays(60)
        );

        return instagramTokenRepository.save(token);
    }

    private String exchangeForLongLivedToken(String shortLivedToken) {
        String url = String.format("%s/access_token?grant_type=ig_exchange_token&client_secret=%s&access_token=%s",
            instagramConfig.getGraphApiUrl(),
            instagramConfig.getClientSecret(),
            shortLivedToken);

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        
        if (response != null && response.containsKey("access_token")) {
            return (String) response.get("access_token");
        }
        return shortLivedToken;
    }

    private String getUserProfile(String accessToken, String userId) {
        String url = String.format("%s/%s?fields=username&access_token=%s",
            instagramConfig.getGraphApiUrl(),
            userId,
            accessToken);

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        
        if (response != null && response.containsKey("username")) {
            return (String) response.get("username");
        }
        return null;
    }

    public Optional<InstagramToken> getTokenForUser(User user) {
        return instagramTokenRepository.findByUser(user)
            .filter(token -> !token.isExpired());
    }

    @Transactional
    public InstagramToken refreshToken(InstagramToken token) {
        String url = String.format("%s/refresh_access_token?grant_type=ig_refresh_token&access_token=%s",
            instagramConfig.getGraphApiUrl(),
            token.getAccessToken());

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        
        if (response != null && response.containsKey("access_token")) {
            token.setAccessToken((String) response.get("access_token"));
            token.setExpiresAt(LocalDateTime.now().plusDays(60));
            return instagramTokenRepository.save(token);
        }
        
        throw new RuntimeException("Failed to refresh token");
    }

    public String createMediaContainer(InstagramToken token, String videoUrl, String caption) {
        String url = String.format("%s/%s/media",
            instagramConfig.getGraphApiUrl(),
            token.getInstagramUserId());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("media_type", "REELS");
        params.add("video_url", videoUrl);
        params.add("caption", caption);
        params.add("access_token", token.getAccessToken());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.postForObject(url, request, Map.class);

        if (response != null && response.containsKey("id")) {
            return (String) response.get("id");
        }
        throw new RuntimeException("Failed to create media container");
    }

    public String publishMedia(InstagramToken token, String containerId) {
        String url = String.format("%s/%s/media_publish",
            instagramConfig.getGraphApiUrl(),
            token.getInstagramUserId());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("creation_id", containerId);
        params.add("access_token", token.getAccessToken());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.postForObject(url, request, Map.class);

        if (response != null && response.containsKey("id")) {
            return (String) response.get("id");
        }
        throw new RuntimeException("Failed to publish media");
    }

    public String getMediaStatus(InstagramToken token, String containerId) {
        String url = String.format("%s/%s?fields=status_code&access_token=%s",
            instagramConfig.getGraphApiUrl(),
            containerId,
            token.getAccessToken());

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        
        if (response != null && response.containsKey("status_code")) {
            return (String) response.get("status_code");
        }
        return "UNKNOWN";
    }

    public boolean isConfigured() {
        return instagramConfig.isConfigured();
    }

    @Transactional
    public void disconnectUser(User user) {
        instagramTokenRepository.findByUser(user).ifPresent(instagramTokenRepository::delete);
    }
}
