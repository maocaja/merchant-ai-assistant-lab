package com.merchant.ai.tools;

import java.math.BigDecimal;

public record SalesData(
        BigDecimal totalSales,
        int transactionCount,
        String period,
        String currency
) {
}
