package com.merchant.ai.assistant;

import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.handler.IntentResponseOptions;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import org.springframework.stereotype.Service;

@Service
public class KeywordAssistantService {

    private final IntentRouter intentRouter;
    private final IntentHandlerRegistry intentHandlerRegistry;

    public KeywordAssistantService(
            IntentRouter intentRouter,
            IntentHandlerRegistry intentHandlerRegistry
    ) {
        this.intentRouter = intentRouter;
        this.intentHandlerRegistry = intentHandlerRegistry;
    }

    public ChatResponse chat(ChatRequest request) {
        IntentType intent = intentRouter.classify(request.message());
        return intentHandlerRegistry.handle(intent, request, IntentResponseOptions.keyword());
    }
}
