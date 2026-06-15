package com.merchant.ai.chat;

import com.merchant.ai.assistant.IntentType;

import java.util.List;

public record ChatResponse(
        String conversationId,
        String answer,
        IntentType intent,
        String source,
        List<String> sourceDocuments,
        boolean partialData
) {
    public ChatResponse(String conversationId, String answer, IntentType intent, String source) {
        this(conversationId, answer, intent, source, List.of(), false);
    }

    public ChatResponse(
            String conversationId,
            String answer,
            IntentType intent,
            String source,
            List<String> sourceDocuments
    ) {
        this(conversationId, answer, intent, source, sourceDocuments, false);
    }
}
