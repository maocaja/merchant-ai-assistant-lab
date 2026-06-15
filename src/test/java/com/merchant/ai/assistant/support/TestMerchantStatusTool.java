package com.merchant.ai.assistant.support;

import com.merchant.ai.tools.MerchantStatusData;
import com.merchant.ai.tools.MerchantStatusTool;

import java.util.function.Supplier;

public class TestMerchantStatusTool implements MerchantStatusTool {

    private final long delayMs;
    private final ConcurrencyTracker tracker;
    private final Supplier<MerchantStatusData> dataSupplier;

    public TestMerchantStatusTool(long delayMs, ConcurrencyTracker tracker) {
        this(delayMs, tracker, () -> new MerchantStatusData("ACTIVE", "LOW", "OK"));
    }

    public TestMerchantStatusTool(long delayMs, ConcurrencyTracker tracker, Supplier<MerchantStatusData> dataSupplier) {
        this.delayMs = delayMs;
        this.tracker = tracker;
        this.dataSupplier = dataSupplier;
    }

    @Override
    public MerchantStatusData getStatus(String merchantId) {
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
