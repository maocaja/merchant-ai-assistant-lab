package com.merchant.ai.tools;

public record MerchantStatusData(
        String status,
        String riskLevel,
        String notes
) {
}
