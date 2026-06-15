package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.rag.RagAnswer;
import com.merchant.ai.rag.RagAnswerService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class KnowledgeQueryHandler implements IntentHandler {

    private final RagAnswerService ragAnswerService;

    public KnowledgeQueryHandler(RagAnswerService ragAnswerService) {
        this.ragAnswerService = ragAnswerService;
    }

    @Override
    public IntentType intent() {
        return IntentType.KNOWLEDGE_QUERY;
    }

    @Override
    public List<String> toolsUsed() {
        return List.of();
    }

    @Override
    public boolean ragUsed() {
        return true;
    }

    @Override
    public ChatResponse handle(ChatRequest request, IntentType intent, IntentResponseOptions options) {
        RagAnswer ragAnswer = ragAnswerService.answer(request.message());

        return new ChatResponse(
                UUID.randomUUID().toString(),
                ragAnswer.answer(),
                intent,
                ResponseSources.RAG,
                ragAnswer.sourceDocuments()
        );
    }
}
