package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class IntentHandlerRegistry {

    private static final String UNSUPPORTED_MESSAGE =
            "Lo siento, no puedo ayudarte con esa consulta todavía.";

    private final Map<IntentType, IntentHandler> handlersByIntent;

    public IntentHandlerRegistry(List<IntentHandler> handlers) {
        this.handlersByIntent = handlers.stream()
                .collect(Collectors.toMap(IntentHandler::intent, Function.identity()));
    }

    public ChatResponse handle(IntentType intent, ChatRequest request, IntentResponseOptions options) {
        if (intent == IntentType.UNSUPPORTED) {
            return new ChatResponse(
                    UUID.randomUUID().toString(),
                    UNSUPPORTED_MESSAGE,
                    intent,
                    options.unsupportedSource()
            );
        }

        return handlerFor(intent).handle(request, intent, options);
    }

    public List<String> resolveToolsUsed(IntentType intent) {
        if (intent == IntentType.UNSUPPORTED) {
            return List.of();
        }
        return handlerFor(intent).toolsUsed();
    }

    public boolean resolveRagUsed(IntentType intent) {
        if (intent == IntentType.UNSUPPORTED) {
            return false;
        }
        return handlerFor(intent).ragUsed();
    }

    private IntentHandler handlerFor(IntentType intent) {
        IntentHandler handler = handlersByIntent.get(intent);
        if (handler == null) {
            throw new IllegalArgumentException("No handler registered for intent: " + intent);
        }
        return handler;
    }
}
