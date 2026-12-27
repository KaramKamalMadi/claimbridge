package com.claimbridge.claim;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claimbridge.routing")
public record RoutingProperties(BigDecimal reviewAmountLimit, Duration maxReportingDelay) {
}
