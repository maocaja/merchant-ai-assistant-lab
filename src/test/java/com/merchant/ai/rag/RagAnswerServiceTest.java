package com.merchant.ai.rag;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RagAnswerServiceTest {

    private RagAnswerService ragAnswerService;

    @BeforeEach
    void setUp() throws Exception {
        ragAnswerService = RagTestSupport.createTestContext().ragAnswerService();
    }

    @Test
    void answersRefundQuestionWithSourceDocuments() {
        RagAnswer answer = ragAnswerService.answer("¿Cómo hago una devolución?");

        assertThat(answer.answer()).contains("devolución");
        assertThat(answer.sourceDocuments()).contains("Política de devoluciones");
    }

    @Test
    void answersDataphoneQuestionWithSourceDocuments() {
        RagAnswer answer = ragAnswerService.answer("¿Qué hago si el datáfono no prende?");

        assertThat(answer.answer()).containsIgnoringCase("datáfono");
        assertThat(answer.sourceDocuments()).contains("Guía del datáfono");
    }

    @Test
    void returnsNotFoundWhenNoRelevantDocument() {
        RagAnswer answer = ragAnswerService.answer("¿Cuál es el clima en Marte?");

        assertThat(answer.answer()).isEqualTo("No encontré información suficiente");
        assertThat(answer.sourceDocuments()).isEmpty();
    }
}
