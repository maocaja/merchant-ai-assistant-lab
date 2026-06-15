package com.merchant.ai.assistant;

import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.config.MerchantAiConfiguration.MerchantAiAvailability;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class AssistantService {

    private final KeywordAssistantService keywordAssistantService;
    private final ObjectProvider<AiAssistantService> aiAssistantService;
    private final MerchantAiAvailability merchantAiAvailability;

    public AssistantService(
            KeywordAssistantService keywordAssistantService,
            ObjectProvider<AiAssistantService> aiAssistantService,
            MerchantAiAvailability merchantAiAvailability
    ) {
        this.keywordAssistantService = keywordAssistantService;
        this.aiAssistantService = aiAssistantService;
        this.merchantAiAvailability = merchantAiAvailability;
    }

    public ChatResponse chat(ChatRequest request) {
        if (merchantAiAvailability.available()) {
            AiAssistantService aiAssistant = aiAssistantService.getIfAvailable();
            if (aiAssistant != null) {
                return aiAssistant.chat(request);
            }
        }

        return keywordAssistantService.chat(request);
    }
}
