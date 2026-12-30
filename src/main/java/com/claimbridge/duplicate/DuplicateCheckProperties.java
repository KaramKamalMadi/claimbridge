package com.claimbridge.duplicate;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("claimbridge.duplicate-check")
public record DuplicateCheckProperties(
        @NotNull @DurationMin(millis = 1) Duration retention,
        @NotNull @DurationMin(millis = 1) Duration lease,
        @NotNull @DurationMin(millis = 1) Duration retryDelay) {
}
