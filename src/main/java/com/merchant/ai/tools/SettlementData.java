package com.merchant.ai.tools;

import java.math.BigDecimal;

public record SettlementData(
        BigDecimal pendingAmount,
        String expectedDate,
        String status,
        String bankStatus
) {
}
