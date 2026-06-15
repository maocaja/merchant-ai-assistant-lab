package com.merchant.ai.assistant.support;

import com.merchant.ai.tools.SettlementData;
import com.merchant.ai.tools.SettlementTool;

import java.math.BigDecimal;
import java.util.function.Supplier;

public class TestSettlementTool implements SettlementTool {

    private final long delayMs;
    private final ConcurrencyTracker tracker;
    private final Supplier<SettlementData> dataSupplier;

    public TestSettlementTool(long delayMs, ConcurrencyTracker tracker) {
        this(delayMs, tracker, () -> new SettlementData(
                new BigDecimal("500.00"), "2026-06-13", "PENDING", "PROCESSING"));
    }

    public TestSettlementTool(long delayMs, ConcurrencyTracker tracker, Supplier<SettlementData> dataSupplier) {
        this.delayMs = delayMs;
        this.tracker = tracker;
        this.dataSupplier = dataSupplier;
    }

    @Override
    public SettlementData getSettlements(String merchantId) {
        tracker.enter();
        try {
            sleep();
            return dataSupplier.get();
        } finally {
            tracker.leave();
        }
    }

    private void sleep() {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted", ex);
            }
        }
    }
}
