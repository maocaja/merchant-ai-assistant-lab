package com.merchant.ai.assistant;

import com.merchant.ai.assistant.support.ConcurrencyTracker;
import com.merchant.ai.assistant.support.ParallelAnalyzerTestSupport;
import com.merchant.ai.assistant.support.TestMerchantStatusTool;
import com.merchant.ai.assistant.support.TestSalesTool;
import com.merchant.ai.assistant.support.TestSettlementTool;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ParallelSettlementAnalyzerTest {

    @Test
    void executesToolsInParallel() {
        ConcurrencyTracker tracker = new ConcurrencyTracker();
        ParallelSettlementAnalyzer analyzer = ParallelAnalyzerTestSupport.create(
                new TestSalesTool(300, tracker),
                new TestSettlementTool(300, tracker),
                new TestMerchantStatusTool(300, tracker),
                2000
        );

        long start = System.currentTimeMillis();
        SettlementAnalysisResult result = analyzer.analyze("merchant-001");
        long elapsed = System.currentTimeMillis() - start;

        assertThat(result.allFailed()).isFalse();
        assertThat(tracker.maxConcurrent()).isGreaterThanOrEqualTo(2);
        assertThat(elapsed).isLessThan(800);
    }

    @Test
    void respondsPartiallyWhenOneToolFails() {
        ParallelSettlementAnalyzer analyzer = ParallelAnalyzerTestSupport.create(
                new TestSalesTool(0, new ConcurrencyTracker(), () -> {
                    throw new RuntimeException("sales down");
                }),
                new TestSettlementTool(0, new ConcurrencyTracker()),
                new TestMerchantStatusTool(0, new ConcurrencyTracker()),
                2000
        );

        SettlementAnalysisResult result = analyzer.analyze("merchant-001");

        assertThat(result.partialData()).isTrue();
        assertThat(result.allFailed()).isFalse();
        assertThat(result.answer()).contains("Análisis parcial");
        assertThat(result.answer()).contains("Liquidación:");
        assertThat(result.sales().success()).isFalse();
    }

    @Test
    void respondsWithControlledErrorWhenAllToolsFail() {
        ParallelSettlementAnalyzer analyzer = ParallelAnalyzerTestSupport.create(
                new TestSalesTool(0, new ConcurrencyTracker(), () -> {
                    throw new RuntimeException("sales down");
                }),
                new TestSettlementTool(0, new ConcurrencyTracker(), () -> {
                    throw new RuntimeException("settlement down");
                }),
                new TestMerchantStatusTool(0, new ConcurrencyTracker(), () -> {
                    throw new RuntimeException("status down");
                }),
                2000
        );

        SettlementAnalysisResult result = analyzer.analyze("merchant-001");

        assertThat(result.allFailed()).isTrue();
        assertThat(result.partialData()).isFalse();
        assertThat(result.answer())
                .isEqualTo("No se pudo consultar la información necesaria para explicar el abono en este momento.");
    }

    @Test
    void timeoutDoesNotCrashApplication() {
        ParallelSettlementAnalyzer analyzer = ParallelAnalyzerTestSupport.create(
                new TestSalesTool(0, new ConcurrencyTracker()),
                new TestSettlementTool(0, new ConcurrencyTracker()),
                new TestMerchantStatusTool(3000, new ConcurrencyTracker()),
                500
        );

        assertThatCode(() -> {
            SettlementAnalysisResult result = analyzer.analyze("merchant-001");
            assertThat(result.partialData()).isTrue();
            assertThat(result.merchantStatus().success()).isFalse();
            assertThat(result.answer()).contains("Estado del comercio: no disponible");
        }).doesNotThrowAnyException();
    }
}
