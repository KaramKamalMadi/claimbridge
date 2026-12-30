package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.claim.RoutingProperties;
import com.claimbridge.duplicate.DuplicateCheckProperties;
import com.claimbridge.outcome.EventProperties;
import com.claimbridge.policycore.PolicyCoreProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

class ConfigurationValidationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(AllProperties.class)
            .withPropertyValues(
                    "claimbridge.policycore.url=http://localhost:8089/policycore",
                    "claimbridge.policycore.timeout=3s",
                    "claimbridge.policycore.retries=2",
                    "claimbridge.policycore.retry-delay=500ms",
                    "claimbridge.policycore.circuit-breaker.failure-rate=50",
                    "claimbridge.policycore.circuit-breaker.sliding-window=10",
                    "claimbridge.policycore.circuit-breaker.minimum-calls=5",
                    "claimbridge.policycore.circuit-breaker.open-duration=30s",
                    "claimbridge.duplicate-check.retention=90d",
                    "claimbridge.duplicate-check.lease=2m",
                    "claimbridge.duplicate-check.retry-delay=30s",
                    "claimbridge.routing.review-amount-limit=2000",
                    "claimbridge.routing.max-reporting-delay=30d",
                    "claimbridge.events.accepted-topic=claims.accepted",
                    "claimbridge.events.review-topic=claims.review",
                    "claimbridge.events.rejected-topic=claims.rejected");

    @Test
    void validConfigurationStarts() {
        runner.run(context -> assertThat(context).hasNotFailed());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "claimbridge.policycore.url            | ' '",
            "claimbridge.policycore.timeout        | 0s",
            "claimbridge.policycore.retries        | -1",
            "claimbridge.policycore.retry-delay    | -1s",
            "claimbridge.policycore.circuit-breaker.failure-rate   | 150",
            "claimbridge.policycore.circuit-breaker.sliding-window | 0",
            "claimbridge.policycore.circuit-breaker.minimum-calls  | 0",
            "claimbridge.policycore.circuit-breaker.open-duration  | 0s",
            "claimbridge.duplicate-check.retention   | 0s",
            "claimbridge.duplicate-check.lease       | 0s",
            "claimbridge.duplicate-check.retry-delay | 0s",
            "claimbridge.routing.review-amount-limit | 0",
            "claimbridge.routing.max-reporting-delay | -1d",
            "claimbridge.events.review-topic         | ' '"})
    void invalidValueStopsStartupNamingTheProperty(String property, String value) {
        runner.withPropertyValues(property + "=" + value).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining("on field '")
                    .hasStackTraceContaining(fieldName(property) + "': rejected value");
        });
    }

    private static String fieldName(String property) {
        String last = property.substring(property.lastIndexOf('.') + 1);
        StringBuilder field = new StringBuilder();
        for (String part : last.split("-")) {
            field.append(field.isEmpty() ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1));
        }
        return field.toString();
    }

    @Test
    void missingSettingStopsStartup() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
                .withUserConfiguration(AllProperties.class)
                .withPropertyValues("claimbridge.routing.max-reporting-delay=30d")
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties({PolicyCoreProperties.class, DuplicateCheckProperties.class,
            RoutingProperties.class, EventProperties.class})
    static class AllProperties {
    }
}
