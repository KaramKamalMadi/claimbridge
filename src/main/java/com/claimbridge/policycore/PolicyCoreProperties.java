package com.claimbridge.policycore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("claimbridge.policycore")
public record PolicyCoreProperties(
        @NotBlank String url,
        @NotNull @DurationMin(millis = 1) Duration timeout,
        @Min(0) int retries,
        @NotNull @DurationMin(millis = 0) Duration retryDelay,
        @NotNull @Valid CircuitBreaker circuitBreaker) {

    public record CircuitBreaker(
            @Min(1) @Max(100) int failureRate,
            @Min(1) int slidingWindow,
            @Min(1) int minimumCalls,
            @NotNull @DurationMin(millis = 1) Duration openDuration) {
    }
}
