package com.merchant.ai.observability;

import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.support.IntentHandlerRegistryTestSupport;
import com.merchant.ai.assistant.support.ParallelAnalyzerTestSupport;
import com.merchant.ai.rag.RagTestSupport;
import com.merchant.ai.tools.FakeMerchantStatusTool;
import com.merchant.ai.tools.FakeSalesTool;
import com.merchant.ai.tools.FakeSettlementTool;

public final class AgentTraceTestSupport {

    private AgentTraceTestSupport() {
    }

    public static IntentHandlerRegistry createIntentHandlerRegistry() throws Exception {
        return IntentHandlerRegistryTestSupport.create(
                new FakeSalesTool(),
                new FakeSettlementTool(),
                RagTestSupport.createTestContext().ragAnswerService(),
                ParallelAnalyzerTestSupport.create(
                        new FakeSalesTool(),
                        new FakeSettlementTool(),
                        new FakeMerchantStatusTool(),
                        2000
                )
        );
    }

    public static AgentTraceService createAgentTraceService(
            InMemoryAgentTraceRepository repository,
            AgentMetrics agentMetrics,
            IntentHandlerRegistry intentHandlerRegistry,
            boolean aiEnabled
    ) {
        return new AgentTraceService(
                repository,
                agentMetrics,
                intentHandlerRegistry,
                new com.merchant.ai.config.MerchantAiConfiguration.MerchantAiAvailability(aiEnabled),
                "gpt-4o-mini"
        );
    }
}
