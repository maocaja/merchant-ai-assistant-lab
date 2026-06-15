package com.merchant.ai.tools;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class FakeSettlementTool implements SettlementTool {

    @Override
    public SettlementData getSettlements(String merchantId) {
        return new SettlementData(
                new BigDecimal("850000.00"),
                "2026-06-13",
                "PENDING",
                "PROCESSING"
        );
    }
}
