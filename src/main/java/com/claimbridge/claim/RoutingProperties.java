package com.claimbridge.claim;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("claimbridge.routing")
public record RoutingProperties(
        @NotNull @Positive BigDecimal reviewAmountLimit,
        @NotNull @DurationMin(millis = 0) Duration maxReportingDelay) {
}
