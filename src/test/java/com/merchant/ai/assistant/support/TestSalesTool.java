package com.merchant.ai.assistant.support;

import com.merchant.ai.tools.SalesData;
import com.merchant.ai.tools.SalesTool;

import java.math.BigDecimal;
import java.util.function.Supplier;

public class TestSalesTool implements SalesTool {

    private final long delayMs;
    private final ConcurrencyTracker tracker;
    private final Supplier<SalesData> dataSupplier;

    public TestSalesTool(long delayMs, ConcurrencyTracker tracker) {
        this(delayMs, tracker, () -> new SalesData(new BigDecimal("1000.00"), 1, "today", "COP"));
    }

    public TestSalesTool(long delayMs, ConcurrencyTracker tracker, Supplier<SalesData> dataSupplier) {
        this.delayMs = delayMs;
        this.tracker = tracker;
        this.dataSupplier = dataSupplier;
    }

    @Override
    public SalesData getSales(String merchantId, String period) {
        return execute();
    }

    private SalesData execute() {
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
