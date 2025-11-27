package com.mopo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "instagram")
public class InstagramConfig {
    
    private String clientId;
    private String clientSecret;
    private String redirectUri;
    private String authorizationUrl = "https://api.instagram.com/oauth/authorize";
    private String tokenUrl = "https://api.instagram.com/oauth/access_token";
    private String graphApiUrl = "https://graph.instagram.com";

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public String getAuthorizationUrl() {
        return authorizationUrl;
    }

    public void setAuthorizationUrl(String authorizationUrl) {
        this.authorizationUrl = authorizationUrl;
    }

    public String getTokenUrl() {
        return tokenUrl;
    }

    public void setTokenUrl(String tokenUrl) {
        this.tokenUrl = tokenUrl;
    }

    public String getGraphApiUrl() {
        return graphApiUrl;
    }

    public void setGraphApiUrl(String graphApiUrl) {
        this.graphApiUrl = graphApiUrl;
    }
    
    public boolean isConfigured() {
        return clientId != null && !clientId.isEmpty() 
            && clientSecret != null && !clientSecret.isEmpty()
            && redirectUri != null && !redirectUri.isEmpty();
    }
}
