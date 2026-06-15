package com.merchant.ai.chat;

import com.merchant.ai.assistant.AssistantService;
import com.merchant.ai.assistant.IntentRouter;
import com.merchant.ai.assistant.KeywordAssistantService;
import com.merchant.ai.assistant.ParallelSettlementAnalyzer;
import com.merchant.ai.assistant.ResilientToolExecutor;
import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.handler.KnowledgeQueryHandler;
import com.merchant.ai.assistant.handler.SalesQueryHandler;
import com.merchant.ai.assistant.handler.SettlementExplanationHandler;
import com.merchant.ai.assistant.handler.SettlementQueryHandler;
import com.merchant.ai.config.AsyncConfiguration;
import com.merchant.ai.config.MerchantAiConfiguration;
import com.merchant.ai.config.RagConfiguration;
import com.merchant.ai.config.ResilienceConfiguration;
import com.merchant.ai.rag.KnowledgeIngestionService;
import com.merchant.ai.rag.KeywordKnowledgeSearchService;
import com.merchant.ai.rag.RagAnswerService;
import com.merchant.ai.observability.AgentMetrics;
import com.merchant.ai.observability.AgentTraceService;
import com.merchant.ai.observability.CorrelationIdFilter;
import com.merchant.ai.observability.InMemoryAgentTraceRepository;
import com.merchant.ai.observability.ObservabilityTestConfiguration;
import com.merchant.ai.tools.FakeMerchantStatusTool;
import com.merchant.ai.tools.FakeSalesTool;
import com.merchant.ai.tools.FakeSettlementTool;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({
        AssistantService.class,
        KeywordAssistantService.class,
        IntentRouter.class,
        FakeSalesTool.class,
        FakeSettlementTool.class,
        FakeMerchantStatusTool.class,
        AsyncConfiguration.class,
        ResilienceConfiguration.class,
        ResilientToolExecutor.class,
        ParallelSettlementAnalyzer.class,
        MerchantAiConfiguration.class,
        RagConfiguration.class,
        KnowledgeIngestionService.class,
        KeywordKnowledgeSearchService.class,
        RagAnswerService.class,
        IntentHandlerRegistry.class,
        SalesQueryHandler.class,
        SettlementQueryHandler.class,
        SettlementExplanationHandler.class,
        KnowledgeQueryHandler.class,
        AgentTraceService.class,
        AgentMetrics.class,
        InMemoryAgentTraceRepository.class,
        CorrelationIdFilter.class,
        ObservabilityTestConfiguration.class
})
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AgentTraceService agentTraceService;

    @Test
    void chatReturnsSalesIntent() throws Exception {
        MvcResult result = mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "¿Cuánto vendí hoy?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId", notNullValue()))
                .andExpect(jsonPath("$.intent", is("SALES_QUERY")))
                .andExpect(jsonPath("$.source", is("TOOL")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("1500000.00")))
                .andReturn();

        String conversationId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.conversationId"
        );
        assertThat(agentTraceService.findByConversationId(conversationId))
                .isPresent()
                .get()
                .satisfies(trace -> {
                    assertThat(trace.getToolsCalled()).containsExactly("SalesTool");
                    assertThat(trace.getMerchantId()).isEqualTo("merchant-001");
                });
    }

    @Test
    void chatReturnsSettlementIntent() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "¿Cuándo me llega el abono?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent", is("SETTLEMENT_QUERY")))
                .andExpect(jsonPath("$.source", is("TOOL")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("850000.00")));
    }

    @Test
    void chatReturnsSettlementExplanationIntent() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "¿Por qué no me llegó el abono?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent", is("SETTLEMENT_EXPLANATION")))
                .andExpect(jsonPath("$.source", is("PARALLEL")))
                .andExpect(jsonPath("$.partialData", is(false)))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Análisis del abono")));
    }

    @Test
    void chatReturnsKnowledgeIntent() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "¿Cómo hago una devolución?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent", is("KNOWLEDGE_QUERY")))
                .andExpect(jsonPath("$.source", is("RAG")))
                .andExpect(jsonPath("$.sourceDocuments", hasSize(org.hamcrest.Matchers.greaterThan(0))))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("devolución")));
    }

    @Test
    void chatReturnsUnsupportedIntent() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "Hola, ¿qué tal?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent", is("UNSUPPORTED")));
    }

    @Test
    void chatRejectsInvalidRequest() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "",
                                  "message": ""
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void chatRejectsMessageTooLong() throws Exception {
        String longMessage = "a".repeat(501);

        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId": "merchant-001",
                                  "message": "%s"
                                }
                                """.formatted(longMessage)))
                .andExpect(status().isBadRequest());
    }
}
