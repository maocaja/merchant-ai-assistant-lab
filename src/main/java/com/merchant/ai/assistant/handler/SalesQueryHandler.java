package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.tools.SalesData;
import com.merchant.ai.tools.SalesTool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class SalesQueryHandler implements IntentHandler {

    private static final String DEFAULT_PERIOD = "today";

    private final SalesTool salesTool;

    public SalesQueryHandler(SalesTool salesTool) {
        this.salesTool = salesTool;
    }

    @Override
    public IntentType intent() {
        return IntentType.SALES_QUERY;
    }

    @Override
    public List<String> toolsUsed() {
        return List.of("SalesTool");
    }

    @Override
    public boolean ragUsed() {
        return false;
    }

    @Override
    public ChatResponse handle(ChatRequest request, IntentType intent, IntentResponseOptions options) {
        SalesData sales = salesTool.getSales(request.merchantId(), DEFAULT_PERIOD);
        if (sales == null && options.controlledSource() != null) {
            return controlledResponse(intent, "No se pudo consultar la información de ventas.", options.controlledSource());
        }

        String answer = "Hoy vendiste $%s %s en %d transacciones."
                .formatted(sales.totalSales(), sales.currency(), sales.transactionCount());

        return new ChatResponse(UUID.randomUUID().toString(), answer, intent, ResponseSources.TOOL);
    }

    private ChatResponse controlledResponse(IntentType intent, String answer, String source) {
        return new ChatResponse(UUID.randomUUID().toString(), answer, intent, source);
    }
}
