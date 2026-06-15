package com.merchant.ai.assistant.support;

import java.util.concurrent.atomic.AtomicInteger;

public class ConcurrencyTracker {

    private final AtomicInteger concurrent = new AtomicInteger();
    private final AtomicInteger maxConcurrent = new AtomicInteger();

    public void enter() {
        int current = concurrent.incrementAndGet();
        maxConcurrent.updateAndGet(max -> Math.max(max, current));
    }

    public void leave() {
        concurrent.decrementAndGet();
    }

    public int maxConcurrent() {
        return maxConcurrent.get();
    }
}
