package com.merchant.ai.assistant.support;

import com.merchant.ai.assistant.ParallelSettlementAnalyzer;
import com.merchant.ai.assistant.ResilientToolExecutor;
import com.merchant.ai.config.AsyncConfiguration;
import com.merchant.ai.config.ResilienceConfiguration;
import com.merchant.ai.config.ResilienceProperties;
import com.merchant.ai.tools.MerchantStatusTool;
import com.merchant.ai.tools.SalesTool;
import com.merchant.ai.tools.SettlementTool;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

public final class ParallelAnalyzerTestSupport {

    private ParallelAnalyzerTestSupport() {
    }

    public static ParallelSettlementAnalyzer create(
            SalesTool salesTool,
            SettlementTool settlementTool,
            MerchantStatusTool merchantStatusTool,
            long timeoutMs
    ) {
        ResilienceConfiguration resilienceConfiguration = new ResilienceConfiguration(new ResilienceProperties());
        ResilientToolExecutor resilientToolExecutor = new ResilientToolExecutor(
                resilienceConfiguration.salesToolCircuitBreaker(),
                resilienceConfiguration.settlementToolCircuitBreaker(),
                resilienceConfiguration.merchantStatusToolCircuitBreaker(),
                resilienceConfiguration.toolRetry()
        );
        ThreadPoolTaskExecutor executor = new AsyncConfiguration().settlementAnalysisExecutor();

        return new ParallelSettlementAnalyzer(
                salesTool,
                settlementTool,
                merchantStatusTool,
                resilientToolExecutor,
                executor,
                timeoutMs
        );
    }
}
