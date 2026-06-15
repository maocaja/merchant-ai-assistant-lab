package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.handler.KnowledgeQueryHandler;
import com.merchant.ai.assistant.handler.SalesQueryHandler;
import com.merchant.ai.assistant.handler.SettlementExplanationHandler;
import com.merchant.ai.assistant.handler.SettlementQueryHandler;
import com.merchant.ai.assistant.ParallelSettlementAnalyzer;
import com.merchant.ai.assistant.ResilientToolExecutor;
import com.merchant.ai.config.AsyncConfiguration;
import com.merchant.ai.config.MerchantAiConfiguration;
import com.merchant.ai.config.RagConfiguration;
import com.merchant.ai.config.ResilienceConfiguration;
import com.merchant.ai.rag.KnowledgeIngestionService;
import com.merchant.ai.rag.KeywordKnowledgeSearchService;
import com.merchant.ai.rag.RagAnswerService;
import com.merchant.ai.tools.FakeMerchantStatusTool;
import com.merchant.ai.tools.FakeSalesTool;
import com.merchant.ai.tools.FakeSettlementTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AgentTraceController.class)
@Import({
        AgentTraceService.class,
        AgentMetrics.class,
        InMemoryAgentTraceRepository.class,
        ObservabilityTestConfiguration.class,
        MerchantAiConfiguration.class,
        IntentHandlerRegistry.class,
        SalesQueryHandler.class,
        SettlementQueryHandler.class,
        SettlementExplanationHandler.class,
        KnowledgeQueryHandler.class,
        FakeSalesTool.class,
        FakeSettlementTool.class,
        FakeMerchantStatusTool.class,
        AsyncConfiguration.class,
        ResilienceConfiguration.class,
        ResilientToolExecutor.class,
        ParallelSettlementAnalyzer.class,
        RagConfiguration.class,
        KnowledgeIngestionService.class,
        KeywordKnowledgeSearchService.class,
        RagAnswerService.class
})
class AgentTraceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AgentTraceService agentTraceService;

    @BeforeEach
    void setUp() {
        CorrelationIdContext.set("corr-trace-001");
    }

    @Test
    void returnsTraceByConversationId() throws Exception {
        String conversationId = UUID.randomUUID().toString();
        ChatResponse response = new ChatResponse(
                conversationId,
                "Hoy vendiste $1500000.00 COP en 42 transacciones.",
                IntentType.SALES_QUERY,
                ResponseSources.TOOL
        );

        agentTraceService.recordSuccess(
                new ChatRequest("merchant-001", "¿Cuánto vendí hoy?"),
                response,
                95
        );

        mockMvc.perform(get("/agent-traces/{conversationId}", conversationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(conversationId))
                .andExpect(jsonPath("$.merchantId").value("merchant-001"))
                .andExpect(jsonPath("$.intent").value("SALES_QUERY"))
                .andExpect(jsonPath("$.source").value("TOOL"))
                .andExpect(jsonPath("$.toolsCalled[0]").value("SalesTool"))
                .andExpect(jsonPath("$.latencyMs").value(95));
    }

    @Test
    void returnsNotFoundWhenTraceDoesNotExist() throws Exception {
        mockMvc.perform(get("/agent-traces/{conversationId}", "missing-id"))
                .andExpect(status().isNotFound());
    }
}
