package com.mopo.dto;

public class WatchProviderDto {
    private Integer providerId;
    private String providerName;
    private String logoUrl;
    private String type; // STREAM, RENT, or BUY

    public WatchProviderDto() {
    }

    public WatchProviderDto(Integer providerId, String providerName, String logoUrl, String type) {
        this.providerId = providerId;
        this.providerName = providerName;
        this.logoUrl = logoUrl;
        this.type = type;
    }

    public Integer getProviderId() {
        return providerId;
    }

    public void setProviderId(Integer providerId) {
        this.providerId = providerId;
    }

    public String getProviderName() {
        return providerName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}
