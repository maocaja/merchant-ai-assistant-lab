package com.merchant.ai.assistant;

import org.springframework.stereotype.Component;

@Component
public class IntentRouter {

    private static final String[] SALES_KEYWORDS = {"vender", "vendí", "ventas"};
    private static final String[] SETTLEMENT_EXPLANATION_KEYWORDS = {
            "por qué no", "porque no", "no me llegó", "no me llego", "no llegó el abono", "no recibí"
    };
    private static final String[] SETTLEMENT_KEYWORDS = {"abono", "pagar", "pago", "liquidación"};
    private static final String[] KNOWLEDGE_KEYWORDS = {"devolución", "datáfono", "política"};

    public IntentType classify(String message) {
        String normalized = message.toLowerCase();

        if (containsAny(normalized, SALES_KEYWORDS)) {
            return IntentType.SALES_QUERY;
        }
        if (containsAny(normalized, SETTLEMENT_EXPLANATION_KEYWORDS)) {
            return IntentType.SETTLEMENT_EXPLANATION;
        }
        if (containsAny(normalized, SETTLEMENT_KEYWORDS)) {
            return IntentType.SETTLEMENT_QUERY;
        }
        if (containsAny(normalized, KNOWLEDGE_KEYWORDS)) {
            return IntentType.KNOWLEDGE_QUERY;
        }
        return IntentType.UNSUPPORTED;
    }

    private boolean containsAny(String text, String[] keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
