package com.mopo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for 3-tier AI provider system.
 * Allows developers to configure different providers (Gemini/Claude) for different cost tiers.
 */
@Configuration
@ConfigurationProperties(prefix = "mopo.ai")
public class AiTierConfig {

    private TierConfig cheap = new TierConfig();
    private TierConfig medium = new TierConfig();
    private TierConfig expensive = new TierConfig();
    private String defaultTier = "cheap";

    public static class TierConfig {
        private String provider = "gemini";
        private String model = "gemini-2.0-flash";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    public TierConfig getCheap() {
        return cheap;
    }

    public void setCheap(TierConfig cheap) {
        this.cheap = cheap;
    }

    public TierConfig getMedium() {
        return medium;
    }

    public void setMedium(TierConfig medium) {
        this.medium = medium;
    }

    public TierConfig getExpensive() {
        return expensive;
    }

    public void setExpensive(TierConfig expensive) {
        this.expensive = expensive;
    }

    public String getDefaultTier() {
        return defaultTier;
    }

    public void setDefaultTier(String defaultTier) {
        this.defaultTier = defaultTier;
    }

    public TierConfig getTierConfig(String tier) {
        return switch (tier.toLowerCase()) {
            case "medium" -> medium;
            case "expensive" -> expensive;
            default -> cheap;
        };
    }
}
