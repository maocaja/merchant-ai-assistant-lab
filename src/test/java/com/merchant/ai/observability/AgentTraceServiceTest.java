package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AgentTraceServiceTest {

    private InMemoryAgentTraceRepository repository;
    private AgentTraceService agentTraceService;

    @BeforeEach
    void setUp() throws Exception {
        repository = new InMemoryAgentTraceRepository();
        AgentMetrics agentMetrics = new AgentMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
        agentTraceService = AgentTraceTestSupport.createAgentTraceService(
                repository,
                agentMetrics,
                AgentTraceTestSupport.createIntentHandlerRegistry(),
                false
        );
        CorrelationIdContext.set("corr-test-001");
    }

    @Test
    void recordsTraceForSalesQueryWithToolCall() {
        ChatResponse response = new ChatResponse(
                UUID.randomUUID().toString(),
                "Hoy vendiste $1500000.00 COP en 42 transacciones.",
                IntentType.SALES_QUERY,
                ResponseSources.TOOL
        );

        AgentTrace trace = agentTraceService.recordSuccess(
                new ChatRequest("merchant-001", "¿Cuánto vendí hoy?"),
                response,
                120
        );

        assertThat(trace.getConversationId()).isEqualTo(response.conversationId());
        assertThat(trace.getMerchantId()).isEqualTo("merchant-001");
        assertThat(trace.getIntent()).isEqualTo(IntentType.SALES_QUERY);
        assertThat(trace.getSource()).isEqualTo("TOOL");
        assertThat(trace.getToolsCalled()).containsExactly("SalesTool");
        assertThat(trace.isRagUsed()).isFalse();
        assertThat(trace.getLatencyMs()).isEqualTo(120);
        assertThat(trace.getStatus()).isEqualTo(TraceStatus.SUCCESS);
        assertThat(repository.findByConversationId(response.conversationId())).isPresent();
    }

    @Test
    void recordsRagDocumentsForKnowledgeQuery() {
        ChatResponse response = new ChatResponse(
                UUID.randomUUID().toString(),
                "Para devolver un producto...",
                IntentType.KNOWLEDGE_QUERY,
                ResponseSources.RAG,
                List.of("docs/devoluciones.md")
        );

        AgentTrace trace = agentTraceService.recordSuccess(
                new ChatRequest("merchant-001", "¿Cómo hago una devolución?"),
                response,
                80
        );

        assertThat(trace.isRagUsed()).isTrue();
        assertThat(trace.getSourceDocuments()).containsExactly("docs/devoluciones.md");
        assertThat(trace.getToolsCalled()).isEmpty();
        assertThat(trace.getSource()).isEqualTo("RAG");
    }

    @Test
    void recordsControlledErrorForUnsupportedIntent() {
        ChatResponse response = new ChatResponse(
                UUID.randomUUID().toString(),
                "Lo siento, no puedo ayudarte con esa consulta todavía.",
                IntentType.UNSUPPORTED,
                ResponseSources.FAKE_ROUTER
        );

        AgentTrace trace = agentTraceService.recordSuccess(
                new ChatRequest("merchant-001", "Hola"),
                response,
                15
        );

        assertThat(trace.getStatus()).isEqualTo(TraceStatus.CONTROLLED);
        assertThat(trace.getErrorCode()).isEqualTo("UNSUPPORTED_INTENT");
        assertThat(trace.getSource()).isEqualTo("FALLBACK");
    }

    @Test
    void recordsControlledErrorForPartialParallelResponse() {
        ChatResponse response = new ChatResponse(
                UUID.randomUUID().toString(),
                "Análisis parcial del abono...",
                IntentType.SETTLEMENT_EXPLANATION,
                ResponseSources.PARALLEL,
                List.of(),
                true
        );

        AgentTrace trace = agentTraceService.recordSuccess(
                new ChatRequest("merchant-001", "¿Por qué no me llegó el abono?"),
                response,
                450
        );

        assertThat(trace.getStatus()).isEqualTo(TraceStatus.CONTROLLED);
        assertThat(trace.getErrorCode()).isEqualTo("PARTIAL_DATA");
        assertThat(trace.getToolsCalled()).containsExactly(
                "SalesTool", "SettlementTool", "MerchantStatusTool"
        );
    }

    @Test
    void recordsModelNameWhenLlmClassificationIsUsed() throws Exception {
        AgentMetrics agentMetrics = new AgentMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
        AgentTraceService aiTraceService = AgentTraceTestSupport.createAgentTraceService(
                repository,
                agentMetrics,
                AgentTraceTestSupport.createIntentHandlerRegistry(),
                true
        );

        ChatResponse response = new ChatResponse(
                UUID.randomUUID().toString(),
                "Lo siento, no puedo ayudarte con esa consulta todavía.",
                IntentType.UNSUPPORTED,
                ResponseSources.LLM
        );

        AgentTrace trace = aiTraceService.recordSuccess(
                new ChatRequest("merchant-001", "Hola"),
                response,
                200
        );

        assertThat(trace.getModelName()).isEqualTo("gpt-4o-mini");
        assertThat(trace.getEstimatedTokens()).isGreaterThan(0);
        assertThat(trace.getSource()).isEqualTo("LLM");
    }
}
