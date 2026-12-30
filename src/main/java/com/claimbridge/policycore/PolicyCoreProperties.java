package com.claimbridge.policycore;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claimbridge.policycore")
public record PolicyCoreProperties(
        String url, Duration timeout, int retries, Duration retryDelay, CircuitBreaker circuitBreaker) {

    public record CircuitBreaker(int failureRate, int slidingWindow, int minimumCalls, Duration openDuration) {
    }
}
