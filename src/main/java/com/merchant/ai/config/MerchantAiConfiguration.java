package com.merchant.ai.config;

import com.merchant.ai.assistant.LlmIntentClassifier;
import com.merchant.ai.assistant.OpenAiIntentClassifier;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MerchantAiProperties.class)
public class MerchantAiConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "merchant.ai", name = "enabled", havingValue = "true")
    @ConditionalOnBean(ChatModel.class)
    public LlmIntentClassifier llmIntentClassifier(ChatModel chatModel) {
        ChatClient chatClient = ChatClient.builder(chatModel).build();
        return new OpenAiIntentClassifier(chatClient);
    }

    @Bean
    public MerchantAiAvailability merchantAiAvailability(
            MerchantAiProperties properties,
            ObjectProvider<ChatModel> chatModel
    ) {
        return new MerchantAiAvailability(properties.isEnabled() && chatModel.getIfAvailable() != null);
    }

    public record MerchantAiAvailability(boolean available) {
    }
}
