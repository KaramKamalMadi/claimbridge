package com.claimbridge.policy;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claimbridge.policycore")
public record PolicyCoreProperties(String url) {
}
