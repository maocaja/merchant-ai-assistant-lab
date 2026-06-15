package com.merchant.ai.assistant;

import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.assistant.support.IntentHandlerRegistryTestSupport;
import com.merchant.ai.assistant.support.ParallelAnalyzerTestSupport;
import com.merchant.ai.rag.RagTestSupport;
import com.merchant.ai.tools.FakeMerchantStatusTool;
import com.merchant.ai.tools.FakeSalesTool;
import com.merchant.ai.tools.FakeSettlementTool;
import com.merchant.ai.tools.SalesData;
import com.merchant.ai.tools.SalesTool;
import com.merchant.ai.tools.SettlementData;
import com.merchant.ai.tools.SettlementTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAssistantServiceTest {

    @Mock
    private LlmIntentClassifier llmIntentClassifier;

    @Mock
    private SalesTool salesTool;

    @Mock
    private SettlementTool settlementTool;

    private AiAssistantService aiAssistantService;

    @BeforeEach
    void setUp() throws Exception {
        var ragAnswerService = RagTestSupport.createTestContext().ragAnswerService();
        var parallelAnalyzer = ParallelAnalyzerTestSupport.create(
                new FakeSalesTool(),
                new FakeSettlementTool(),
                new FakeMerchantStatusTool(),
                2000
        );
        aiAssistantService = new AiAssistantService(
                llmIntentClassifier,
                IntentHandlerRegistryTestSupport.create(
                        salesTool,
                        settlementTool,
                        ragAnswerService,
                        parallelAnalyzer
                )
        );
    }

    @Test
    void callsSalesToolWhenLlmClassifiesSalesQuery() {
        when(llmIntentClassifier.classify("merchant-001", "¿Cuánto facturé hoy?"))
                .thenReturn(IntentType.SALES_QUERY);
        when(salesTool.getSales("merchant-001", "today"))
                .thenReturn(new SalesData(new BigDecimal("1500000.00"), 42, "today", "COP"));

        ChatResponse response = aiAssistantService.chat(
                new ChatRequest("merchant-001", "¿Cuánto facturé hoy?")
        );

        verify(llmIntentClassifier).classify("merchant-001", "¿Cuánto facturé hoy?");
        verify(salesTool).getSales("merchant-001", "today");
        verifyNoInteractions(settlementTool);
        assertThat(response.intent()).isEqualTo(IntentType.SALES_QUERY);
        assertThat(response.source()).isEqualTo(ResponseSources.TOOL);
    }

    @Test
    void callsSettlementToolWhenLlmClassifiesSettlementQuery() {
        when(llmIntentClassifier.classify("merchant-001", "¿Cuándo recibo mi liquidación?"))
                .thenReturn(IntentType.SETTLEMENT_QUERY);
        when(settlementTool.getSettlements("merchant-001"))
                .thenReturn(new SettlementData(
                        new BigDecimal("850000.00"),
                        "2026-06-13",
                        "PENDING",
                        "PROCESSING"
                ));

        ChatResponse response = aiAssistantService.chat(
                new ChatRequest("merchant-001", "¿Cuándo recibo mi liquidación?")
        );

        verify(settlementTool).getSettlements("merchant-001");
        verifyNoInteractions(salesTool);
        assertThat(response.intent()).isEqualTo(IntentType.SETTLEMENT_QUERY);
        assertThat(response.source()).isEqualTo(ResponseSources.TOOL);
    }

    @Test
    void usesRagForKnowledgeQuery() {
        when(llmIntentClassifier.classify("merchant-001", "¿Cómo hago una devolución?"))
                .thenReturn(IntentType.KNOWLEDGE_QUERY);

        ChatResponse response = aiAssistantService.chat(
                new ChatRequest("merchant-001", "¿Cómo hago una devolución?")
        );

        verifyNoInteractions(salesTool);
        verifyNoInteractions(settlementTool);
        assertThat(response.source()).isEqualTo(ResponseSources.RAG);
        assertThat(response.sourceDocuments()).isNotEmpty();
    }

    @Test
    void doesNotCallToolsForUnsupportedLlmClassification() {
        when(llmIntentClassifier.classify("merchant-001", "Hola"))
                .thenReturn(IntentType.UNSUPPORTED);

        ChatResponse response = aiAssistantService.chat(
                new ChatRequest("merchant-001", "Hola")
        );

        verifyNoInteractions(salesTool);
        verifyNoInteractions(settlementTool);
        assertThat(response.intent()).isEqualTo(IntentType.UNSUPPORTED);
        assertThat(response.source()).isEqualTo(ResponseSources.LLM);
    }
}
