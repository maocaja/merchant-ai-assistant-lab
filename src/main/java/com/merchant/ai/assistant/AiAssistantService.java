package com.merchant.ai.assistant;

import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.handler.IntentResponseOptions;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnBean(LlmIntentClassifier.class)
public class AiAssistantService {

    private final LlmIntentClassifier llmIntentClassifier;
    private final IntentHandlerRegistry intentHandlerRegistry;

    public AiAssistantService(
            LlmIntentClassifier llmIntentClassifier,
            IntentHandlerRegistry intentHandlerRegistry
    ) {
        this.llmIntentClassifier = llmIntentClassifier;
        this.intentHandlerRegistry = intentHandlerRegistry;
    }

    public ChatResponse chat(ChatRequest request) {
        IntentType intent = llmIntentClassifier.classify(request.merchantId(), request.message());
        return intentHandlerRegistry.handle(intent, request, IntentResponseOptions.ai());
    }
}
