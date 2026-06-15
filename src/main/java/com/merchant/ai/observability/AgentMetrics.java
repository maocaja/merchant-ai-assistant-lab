package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class AgentMetrics {

    private final MeterRegistry meterRegistry;

    public AgentMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void recordChat(AgentTrace trace) {
        meterRegistry.counter(
                "agent.chat.requests",
                "intent", trace.getIntent().name(),
                "source", trace.getSource(),
                "status", trace.getStatus().name()
        ).increment();

        meterRegistry.timer(
                "agent.chat.latency",
                "intent", trace.getIntent().name(),
                "source", trace.getSource()
        ).record(trace.getLatencyMs(), java.util.concurrent.TimeUnit.MILLISECONDS);
    }
}
