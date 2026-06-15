package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.tools.SettlementData;
import com.merchant.ai.tools.SettlementTool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class SettlementQueryHandler implements IntentHandler {

    private final SettlementTool settlementTool;

    public SettlementQueryHandler(SettlementTool settlementTool) {
        this.settlementTool = settlementTool;
    }

    @Override
    public IntentType intent() {
        return IntentType.SETTLEMENT_QUERY;
    }

    @Override
    public List<String> toolsUsed() {
        return List.of("SettlementTool");
    }

    @Override
    public boolean ragUsed() {
        return false;
    }

    @Override
    public ChatResponse handle(ChatRequest request, IntentType intent, IntentResponseOptions options) {
        SettlementData settlement = settlementTool.getSettlements(request.merchantId());
        if (settlement == null && options.controlledSource() != null) {
            return controlledResponse(intent, "No se pudo consultar la información de abonos.", options.controlledSource());
        }

        String answer = "Tienes un abono pendiente de $%s COP. Fecha estimada: %s. Estado: %s (%s)."
                .formatted(
                        settlement.pendingAmount(),
                        settlement.expectedDate(),
                        settlement.status(),
                        settlement.bankStatus()
                );

        return new ChatResponse(UUID.randomUUID().toString(), answer, intent, ResponseSources.TOOL);
    }

    private ChatResponse controlledResponse(IntentType intent, String answer, String source) {
        return new ChatResponse(UUID.randomUUID().toString(), answer, intent, source);
    }
}
