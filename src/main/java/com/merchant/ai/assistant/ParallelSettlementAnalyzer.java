package com.merchant.ai.assistant;

import com.merchant.ai.tools.MerchantStatusData;
import com.merchant.ai.tools.MerchantStatusTool;
import com.merchant.ai.tools.SalesData;
import com.merchant.ai.tools.SalesTool;
import com.merchant.ai.tools.SettlementData;
import com.merchant.ai.tools.SettlementTool;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
public class ParallelSettlementAnalyzer {

    private static final String DEFAULT_PERIOD = "today";
    private static final String SALES_TOOL = "SalesTool";
    private static final String SETTLEMENT_TOOL = "SettlementTool";
    private static final String MERCHANT_STATUS_TOOL = "MerchantStatusTool";

    private final SalesTool salesTool;
    private final SettlementTool settlementTool;
    private final MerchantStatusTool merchantStatusTool;
    private final ResilientToolExecutor resilientToolExecutor;
    private final ThreadPoolTaskExecutor settlementAnalysisExecutor;
    private final long toolTimeoutMs;

    public ParallelSettlementAnalyzer(
            SalesTool salesTool,
            SettlementTool settlementTool,
            MerchantStatusTool merchantStatusTool,
            ResilientToolExecutor resilientToolExecutor,
            @Qualifier("settlementAnalysisExecutor") ThreadPoolTaskExecutor settlementAnalysisExecutor,
            @Value("${merchant.parallel.tool-timeout-ms:2000}") long toolTimeoutMs
    ) {
        this.salesTool = salesTool;
        this.settlementTool = settlementTool;
        this.merchantStatusTool = merchantStatusTool;
        this.resilientToolExecutor = resilientToolExecutor;
        this.settlementAnalysisExecutor = settlementAnalysisExecutor;
        this.toolTimeoutMs = toolTimeoutMs;
    }

    public SettlementAnalysisResult analyze(String merchantId) {
        CompletableFuture<ToolResult<SalesData>> salesFuture = executeAsync(
                SALES_TOOL,
                () -> resilientToolExecutor.executeSalesTool(() -> salesTool.getSales(merchantId, DEFAULT_PERIOD))
        );

        CompletableFuture<ToolResult<SettlementData>> settlementFuture = executeAsync(
                SETTLEMENT_TOOL,
                () -> resilientToolExecutor.executeSettlementTool(() -> settlementTool.getSettlements(merchantId))
        );

        CompletableFuture<ToolResult<MerchantStatusData>> statusFuture = executeAsync(
                MERCHANT_STATUS_TOOL,
                () -> resilientToolExecutor.executeMerchantStatusTool(() -> merchantStatusTool.getStatus(merchantId))
        );

        ToolResult<SalesData> sales = await(salesFuture);
        ToolResult<SettlementData> settlement = await(settlementFuture);
        ToolResult<MerchantStatusData> merchantStatus = await(statusFuture);

        int successCount = countSuccesses(sales, settlement, merchantStatus);
        boolean allFailed = successCount == 0;
        boolean partialData = successCount > 0 && successCount < 3;

        String answer = buildAnswer(sales, settlement, merchantStatus, allFailed, partialData);

        return new SettlementAnalysisResult(sales, settlement, merchantStatus, partialData, allFailed, answer);
    }

    private <T> CompletableFuture<ToolResult<T>> executeAsync(String toolName, CallableSupplier<T> supplier) {
        return CompletableFuture
                .supplyAsync(() -> {
                    try {
                        T data = supplier.get();
                        return ToolResult.success(toolName, data);
                    } catch (Exception ex) {
                        return ToolResult.<T>failure(toolName, ex.getMessage());
                    }
                }, settlementAnalysisExecutor)
                .orTimeout(toolTimeoutMs, TimeUnit.MILLISECONDS)
                .handle((result, ex) -> {
                    if (ex != null) {
                        return ToolResult.<T>failure(toolName, ex.getMessage());
                    }
                    return result;
                });
    }

    private <T> ToolResult<T> await(CompletableFuture<ToolResult<T>> future) {
        return future.join();
    }

    private int countSuccesses(ToolResult<?>... results) {
        int count = 0;
        for (ToolResult<?> result : results) {
            if (result.success()) {
                count++;
            }
        }
        return count;
    }

    private String buildAnswer(
            ToolResult<SalesData> sales,
            ToolResult<SettlementData> settlement,
            ToolResult<MerchantStatusData> merchantStatus,
            boolean allFailed,
            boolean partialData
    ) {
        if (allFailed) {
            return "No se pudo consultar la información necesaria para explicar el abono en este momento.";
        }

        List<String> sections = new ArrayList<>();

        if (sales.success()) {
            SalesData data = sales.data();
            sections.add("Ventas recientes: $%s %s en %d transacciones."
                    .formatted(data.totalSales(), data.currency(), data.transactionCount()));
        } else {
            sections.add("Ventas recientes: no disponible (%s).".formatted(sales.errorMessage()));
        }

        if (settlement.success()) {
            SettlementData data = settlement.data();
            sections.add("Liquidación: $%s COP, fecha estimada %s, estado %s (%s)."
                    .formatted(data.pendingAmount(), data.expectedDate(), data.status(), data.bankStatus()));
        } else {
            sections.add("Liquidación: no disponible (%s).".formatted(settlement.errorMessage()));
        }

        if (merchantStatus.success()) {
            MerchantStatusData data = merchantStatus.data();
            sections.add("Estado del comercio: %s, riesgo %s. %s"
                    .formatted(data.status(), data.riskLevel(), data.notes()));
        } else {
            sections.add("Estado del comercio: no disponible (%s).".formatted(merchantStatus.errorMessage()));
        }

        String prefix = partialData
                ? "Análisis parcial del abono (algunas fuentes no respondieron):\n"
                : "Análisis del abono:\n";

        return prefix + String.join("\n", sections);
    }

    @FunctionalInterface
    private interface CallableSupplier<T> {
        T get() throws Exception;
    }
}
