package com.merchant.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "merchant.ai")
public class MerchantAiProperties {

    /**
     * When true and OPENAI_API_KEY is set, the assistant uses Spring AI for intent classification.
     */
    private boolean enabled = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
