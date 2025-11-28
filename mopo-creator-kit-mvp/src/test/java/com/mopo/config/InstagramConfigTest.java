package com.mopo.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class InstagramConfigTest {

    @Autowired
    private InstagramConfig instagramConfig;

    @Test
    void testDefaultValues() {
        assertEquals("https://api.instagram.com/oauth/authorize", instagramConfig.getAuthorizationUrl());
        assertEquals("https://api.instagram.com/oauth/access_token", instagramConfig.getTokenUrl());
        assertEquals("https://graph.instagram.com", instagramConfig.getGraphApiUrl());
    }

    @Test
    void testIsConfiguredFalseWhenNullClientId() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId(null);
        config.setClientSecret("secret");
        config.setRedirectUri("http://localhost/callback");
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredFalseWhenEmptyClientId() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("");
        config.setClientSecret("secret");
        config.setRedirectUri("http://localhost/callback");
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredFalseWhenNullClientSecret() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("client-id");
        config.setClientSecret(null);
        config.setRedirectUri("http://localhost/callback");
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredFalseWhenEmptyClientSecret() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("client-id");
        config.setClientSecret("");
        config.setRedirectUri("http://localhost/callback");
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredFalseWhenNullRedirectUri() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("client-id");
        config.setClientSecret("secret");
        config.setRedirectUri(null);
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredFalseWhenEmptyRedirectUri() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("client-id");
        config.setClientSecret("secret");
        config.setRedirectUri("");
        
        assertFalse(config.isConfigured());
    }

    @Test
    void testIsConfiguredTrueWhenAllSet() {
        InstagramConfig config = new InstagramConfig();
        config.setClientId("client-id");
        config.setClientSecret("secret");
        config.setRedirectUri("http://localhost/callback");
        
        assertTrue(config.isConfigured());
    }

    @Test
    void testSettersAndGetters() {
        InstagramConfig config = new InstagramConfig();
        
        config.setClientId("test-client-id");
        config.setClientSecret("test-client-secret");
        config.setRedirectUri("http://localhost:8080/callback");
        config.setAuthorizationUrl("https://custom-auth.com/authorize");
        config.setTokenUrl("https://custom-auth.com/token");
        config.setGraphApiUrl("https://custom-graph.com");
        
        assertEquals("test-client-id", config.getClientId());
        assertEquals("test-client-secret", config.getClientSecret());
        assertEquals("http://localhost:8080/callback", config.getRedirectUri());
        assertEquals("https://custom-auth.com/authorize", config.getAuthorizationUrl());
        assertEquals("https://custom-auth.com/token", config.getTokenUrl());
        assertEquals("https://custom-graph.com", config.getGraphApiUrl());
    }

    @Test
    void testTestProfileNotConfigured() {
        // In test profile, Instagram should not be configured
        assertFalse(instagramConfig.isConfigured());
    }
}
