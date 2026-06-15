package com.merchant.ai.assistant;

import com.merchant.ai.tools.MerchantStatusData;
import com.merchant.ai.tools.SalesData;
import com.merchant.ai.tools.SettlementData;

public record SettlementAnalysisResult(
        ToolResult<SalesData> sales,
        ToolResult<SettlementData> settlement,
        ToolResult<MerchantStatusData> merchantStatus,
        boolean partialData,
        boolean allFailed,
        String answer
) {
}
