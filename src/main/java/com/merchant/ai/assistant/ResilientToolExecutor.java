package com.merchant.ai.assistant;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import org.springframework.stereotype.Component;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

@Component
public class ResilientToolExecutor {

    private final CircuitBreaker salesToolCircuitBreaker;
    private final CircuitBreaker settlementToolCircuitBreaker;
    private final CircuitBreaker merchantStatusToolCircuitBreaker;
    private final Retry toolRetry;

    public ResilientToolExecutor(
            CircuitBreaker salesToolCircuitBreaker,
            CircuitBreaker settlementToolCircuitBreaker,
            CircuitBreaker merchantStatusToolCircuitBreaker,
            Retry toolRetry
    ) {
        this.salesToolCircuitBreaker = salesToolCircuitBreaker;
        this.settlementToolCircuitBreaker = settlementToolCircuitBreaker;
        this.merchantStatusToolCircuitBreaker = merchantStatusToolCircuitBreaker;
        this.toolRetry = toolRetry;
    }

    public <T> T executeSalesTool(Supplier<T> supplier) {
        return execute(salesToolCircuitBreaker, supplier);
    }

    public <T> T executeSettlementTool(Supplier<T> supplier) {
        return execute(settlementToolCircuitBreaker, supplier);
    }

    public <T> T executeMerchantStatusTool(Supplier<T> supplier) {
        return execute(merchantStatusToolCircuitBreaker, supplier);
    }

    private <T> T execute(CircuitBreaker circuitBreaker, Supplier<T> supplier) {
        Callable<T> callable = () -> supplier.get();
        Callable<T> retryable = Retry.decorateCallable(toolRetry, callable);
        Callable<T> resilient = CircuitBreaker.decorateCallable(circuitBreaker, retryable);
        try {
            return resilient.call();
        } catch (Exception ex) {
            throw new ToolExecutionException(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(), ex);
        }
    }
}
