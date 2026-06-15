package com.merchant.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "merchant.internal")
public class MerchantInternalProperties {

    private String token = "";

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(token);
    }

    public boolean isValid(String provided) {
        return isConfigured() && token.equals(provided);
    }
}
