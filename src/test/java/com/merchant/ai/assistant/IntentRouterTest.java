package com.merchant.ai.assistant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IntentRouterTest {

    private IntentRouter intentRouter;

    @BeforeEach
    void setUp() {
        intentRouter = new IntentRouter();
    }

    @Test
    void classifiesSalesQuery() {
        assertThat(intentRouter.classify("¿Cuánto vendí hoy?"))
                .isEqualTo(IntentType.SALES_QUERY);
        assertThat(intentRouter.classify("Quiero ver mis ventas del mes"))
                .isEqualTo(IntentType.SALES_QUERY);
        assertThat(intentRouter.classify("¿Cuánto puedo vender mañana?"))
                .isEqualTo(IntentType.SALES_QUERY);
    }

    @Test
    void classifiesSettlementExplanation() {
        assertThat(intentRouter.classify("¿Por qué no me llegó el abono?"))
                .isEqualTo(IntentType.SETTLEMENT_EXPLANATION);
        assertThat(intentRouter.classify("No me llego el abono de ayer"))
                .isEqualTo(IntentType.SETTLEMENT_EXPLANATION);
    }

    @Test
    void classifiesSettlementQuery() {
        assertThat(intentRouter.classify("¿Cuándo me llega el abono?"))
                .isEqualTo(IntentType.SETTLEMENT_QUERY);
        assertThat(intentRouter.classify("¿Cuándo es mi próximo pago?"))
                .isEqualTo(IntentType.SETTLEMENT_QUERY);
        assertThat(intentRouter.classify("Estado de mi liquidación"))
                .isEqualTo(IntentType.SETTLEMENT_QUERY);
    }

    @Test
    void classifiesKnowledgeQuery() {
        assertThat(intentRouter.classify("¿Cómo hago una devolución?"))
                .isEqualTo(IntentType.KNOWLEDGE_QUERY);
        assertThat(intentRouter.classify("¿Qué hago si el datáfono no funciona?"))
                .isEqualTo(IntentType.KNOWLEDGE_QUERY);
        assertThat(intentRouter.classify("¿Cuál es la política de reembolsos?"))
                .isEqualTo(IntentType.KNOWLEDGE_QUERY);
    }

    @Test
    void classifiesUnsupportedMessage() {
        assertThat(intentRouter.classify("Hola, ¿qué tal?"))
                .isEqualTo(IntentType.UNSUPPORTED);
        assertThat(intentRouter.classify("Necesito hablar con un humano"))
                .isEqualTo(IntentType.UNSUPPORTED);
    }
}
