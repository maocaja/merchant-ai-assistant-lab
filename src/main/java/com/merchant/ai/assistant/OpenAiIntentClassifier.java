package com.merchant.ai.assistant;

import org.springframework.ai.chat.client.ChatClient;

public class OpenAiIntentClassifier implements LlmIntentClassifier {

    private final ChatClient chatClient;

    public OpenAiIntentClassifier(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @Override
    public IntentType classify(String merchantId, String message) {
        String response = chatClient.prompt()
                .system(SystemPrompts.INTENT_CLASSIFIER)
                .user("""
                        merchantId: %s
                        message: %s
                        """.formatted(merchantId, message))
                .call()
                .content();

        return parseIntent(response);
    }

    static IntentType parseIntent(String response) {
        if (response == null || response.isBlank()) {
            return IntentType.UNSUPPORTED;
        }

        String normalized = response.trim().toUpperCase();
        if (normalized.contains("SALES_QUERY")) {
            return IntentType.SALES_QUERY;
        }
        if (normalized.contains("SETTLEMENT_EXPLANATION")) {
            return IntentType.SETTLEMENT_EXPLANATION;
        }
        if (normalized.contains("SETTLEMENT_QUERY")) {
            return IntentType.SETTLEMENT_QUERY;
        }
        if (normalized.contains("KNOWLEDGE_QUERY")) {
            return IntentType.KNOWLEDGE_QUERY;
        }
        if (normalized.contains("UNSUPPORTED")) {
            return IntentType.UNSUPPORTED;
        }

        try {
            return IntentType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return IntentType.UNSUPPORTED;
        }
    }
}
