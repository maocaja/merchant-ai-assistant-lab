package com.merchant.ai.assistant.support;

import com.merchant.ai.assistant.ParallelSettlementAnalyzer;
import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.handler.KnowledgeQueryHandler;
import com.merchant.ai.assistant.handler.SalesQueryHandler;
import com.merchant.ai.assistant.handler.SettlementExplanationHandler;
import com.merchant.ai.assistant.handler.SettlementQueryHandler;
import com.merchant.ai.rag.RagAnswerService;
import com.merchant.ai.tools.SalesTool;
import com.merchant.ai.tools.SettlementTool;

import java.util.List;

public final class IntentHandlerRegistryTestSupport {

    private IntentHandlerRegistryTestSupport() {
    }

    public static IntentHandlerRegistry create(
            SalesTool salesTool,
            SettlementTool settlementTool,
            RagAnswerService ragAnswerService,
            ParallelSettlementAnalyzer parallelSettlementAnalyzer
    ) {
        return new IntentHandlerRegistry(List.of(
                new SalesQueryHandler(salesTool),
                new SettlementQueryHandler(settlementTool),
                new SettlementExplanationHandler(parallelSettlementAnalyzer),
                new KnowledgeQueryHandler(ragAnswerService)
        ));
    }
}
