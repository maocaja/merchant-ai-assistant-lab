package com.merchant.ai.assistant;

import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.config.MerchantAiConfiguration.MerchantAiAvailability;
import com.merchant.ai.assistant.support.IntentHandlerRegistryTestSupport;
import com.merchant.ai.assistant.support.ParallelAnalyzerTestSupport;
import com.merchant.ai.rag.RagTestSupport;
import com.merchant.ai.tools.FakeMerchantStatusTool;
import com.merchant.ai.tools.FakeSalesTool;
import com.merchant.ai.tools.FakeSettlementTool;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantServiceFallbackTest {

    @Test
    void fallsBackToKeywordAssistantWhenAiIsNotAvailable() throws Exception {
        KeywordAssistantService keywordAssistant = createKeywordAssistant();

        AssistantService service = new AssistantService(
                keywordAssistant,
                unavailableAiProvider(),
                new MerchantAiAvailability(false)
        );

        ChatResponse response = service.chat(
                new ChatRequest("merchant-001", "¿Cuánto vendí hoy?")
        );

        assertThat(response.intent()).isEqualTo(IntentType.SALES_QUERY);
        assertThat(response.source()).isEqualTo(ResponseSources.TOOL);
    }

    @Test
    void usesAiAssistantWhenAvailable() throws Exception {
        var ragContext = RagTestSupport.createTestContext();

        KeywordAssistantService keywordAssistant = new KeywordAssistantService(
                new IntentRouter(),
                IntentHandlerRegistryTestSupport.create(
                        new FakeSalesTool(),
                        new FakeSettlementTool(),
                        ragContext.ragAnswerService(),
                        createParallelAnalyzer()
                )
        );

        LlmIntentClassifier llmClassifier = (merchantId, message) -> IntentType.SALES_QUERY;
        AiAssistantService aiAssistant = new AiAssistantService(
                llmClassifier,
                IntentHandlerRegistryTestSupport.create(
                        new FakeSalesTool(),
                        new FakeSettlementTool(),
                        ragContext.ragAnswerService(),
                        createParallelAnalyzer()
                )
        );

        AssistantService service = new AssistantService(
                keywordAssistant,
                fixedAiProvider(aiAssistant),
                new MerchantAiAvailability(true)
        );

        // "facturé" no matchea keywords; solo el LLM lo clasifica como ventas
        ChatResponse response = service.chat(
                new ChatRequest("merchant-001", "¿Cuánto facturé hoy?")
        );

        assertThat(response.intent()).isEqualTo(IntentType.SALES_QUERY);
        assertThat(response.source()).isEqualTo(ResponseSources.TOOL);
        assertThat(response.answer()).contains("1500000.00");
    }

    private KeywordAssistantService createKeywordAssistant() throws Exception {
        var ragAnswerService = RagTestSupport.createTestContext().ragAnswerService();
        return new KeywordAssistantService(
                new IntentRouter(),
                IntentHandlerRegistryTestSupport.create(
                        new FakeSalesTool(),
                        new FakeSettlementTool(),
                        ragAnswerService,
                        createParallelAnalyzer()
                )
        );
    }

    private ParallelSettlementAnalyzer createParallelAnalyzer() {
        return ParallelAnalyzerTestSupport.create(
                new FakeSalesTool(),
                new FakeSettlementTool(),
                new FakeMerchantStatusTool(),
                2000
        );
    }

    private ObjectProvider<AiAssistantService> unavailableAiProvider() {
        return new ObjectProvider<>() {
            @Override
            public AiAssistantService getObject() {
                return null;
            }

            @Override
            public AiAssistantService getObject(Object... args) {
                return null;
            }

            @Override
            public AiAssistantService getIfAvailable() {
                return null;
            }

            @Override
            public AiAssistantService getIfUnique() {
                return null;
            }
        };
    }

    private ObjectProvider<AiAssistantService> fixedAiProvider(AiAssistantService aiAssistant) {
        return new ObjectProvider<>() {
            @Override
            public AiAssistantService getObject() {
                return aiAssistant;
            }

            @Override
            public AiAssistantService getObject(Object... args) {
                return aiAssistant;
            }

            @Override
            public AiAssistantService getIfAvailable() {
                return aiAssistant;
            }

            @Override
            public AiAssistantService getIfUnique() {
                return aiAssistant;
            }
        };
    }
}
