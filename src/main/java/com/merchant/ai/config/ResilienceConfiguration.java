package com.merchant.ai.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(ResilienceProperties.class)
public class ResilienceConfiguration {

    private final ResilienceProperties properties;

    public ResilienceConfiguration(ResilienceProperties properties) {
        this.properties = properties;
    }

    @Bean
    public CircuitBreaker salesToolCircuitBreaker() {
        return CircuitBreaker.of("salesTool", defaultCircuitBreakerConfig());
    }

    @Bean
    public CircuitBreaker settlementToolCircuitBreaker() {
        return CircuitBreaker.of("settlementTool", defaultCircuitBreakerConfig());
    }

    @Bean
    public CircuitBreaker merchantStatusToolCircuitBreaker() {
        return CircuitBreaker.of("merchantStatusTool", defaultCircuitBreakerConfig());
    }

    @Bean
    public Retry toolRetry() {
        ResilienceProperties.Retry retry = properties.getRetry();
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(retry.getMaxAttempts())
                .waitDuration(Duration.ofMillis(retry.getWaitDurationMs()))
                .build();
        return Retry.of("toolRetry", config);
    }

    private CircuitBreakerConfig defaultCircuitBreakerConfig() {
        ResilienceProperties.CircuitBreaker circuitBreaker = properties.getCircuitBreaker();
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(circuitBreaker.getSlidingWindowSize())
                .failureRateThreshold(circuitBreaker.getFailureRateThreshold())
                .waitDurationInOpenState(Duration.ofSeconds(circuitBreaker.getWaitDurationInOpenStateSeconds()))
                .build();
    }
}
