package com.merchant.ai.assistant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenAiIntentClassifierTest {

    @Test
    void parsesExactIntentValues() {
        assertThat(OpenAiIntentClassifier.parseIntent("SALES_QUERY")).isEqualTo(IntentType.SALES_QUERY);
        assertThat(OpenAiIntentClassifier.parseIntent("SETTLEMENT_EXPLANATION"))
                .isEqualTo(IntentType.SETTLEMENT_EXPLANATION);
        assertThat(OpenAiIntentClassifier.parseIntent("SETTLEMENT_QUERY")).isEqualTo(IntentType.SETTLEMENT_QUERY);
        assertThat(OpenAiIntentClassifier.parseIntent("KNOWLEDGE_QUERY")).isEqualTo(IntentType.KNOWLEDGE_QUERY);
        assertThat(OpenAiIntentClassifier.parseIntent("UNSUPPORTED")).isEqualTo(IntentType.UNSUPPORTED);
    }

    @Test
    void parsesIntentFromNoisyLlmResponse() {
        assertThat(OpenAiIntentClassifier.parseIntent("The intent is SALES_QUERY for this message"))
                .isEqualTo(IntentType.SALES_QUERY);
    }

    @Test
    void fallsBackToUnsupportedForUnknownResponse() {
        assertThat(OpenAiIntentClassifier.parseIntent("I don't know")).isEqualTo(IntentType.UNSUPPORTED);
        assertThat(OpenAiIntentClassifier.parseIntent("")).isEqualTo(IntentType.UNSUPPORTED);
        assertThat(OpenAiIntentClassifier.parseIntent(null)).isEqualTo(IntentType.UNSUPPORTED);
    }
}
