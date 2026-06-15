package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ParallelSettlementAnalyzer;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.assistant.SettlementAnalysisResult;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class SettlementExplanationHandler implements IntentHandler {

    private final ParallelSettlementAnalyzer parallelSettlementAnalyzer;

    public SettlementExplanationHandler(ParallelSettlementAnalyzer parallelSettlementAnalyzer) {
        this.parallelSettlementAnalyzer = parallelSettlementAnalyzer;
    }

    @Override
    public IntentType intent() {
        return IntentType.SETTLEMENT_EXPLANATION;
    }

    @Override
    public List<String> toolsUsed() {
        return List.of("SalesTool", "SettlementTool", "MerchantStatusTool");
    }

    @Override
    public boolean ragUsed() {
        return false;
    }

    @Override
    public ChatResponse handle(ChatRequest request, IntentType intent, IntentResponseOptions options) {
        SettlementAnalysisResult analysis = parallelSettlementAnalyzer.analyze(request.merchantId());

        return new ChatResponse(
                UUID.randomUUID().toString(),
                analysis.answer(),
                intent,
                ResponseSources.PARALLEL,
                List.of(),
                analysis.partialData()
        );
    }
}
