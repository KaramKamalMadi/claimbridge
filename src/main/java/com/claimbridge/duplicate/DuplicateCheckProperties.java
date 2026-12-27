package com.claimbridge.duplicate;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claimbridge.duplicate-check")
public record DuplicateCheckProperties(Duration retention, Duration lease, Duration retryDelay) {
}
