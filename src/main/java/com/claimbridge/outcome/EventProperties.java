package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("claimbridge.events")
public record EventProperties(@NotBlank String acceptedTopic, @NotBlank String reviewTopic, @NotBlank String rejectedTopic) {

    public String topicFor(Claim claim) {
        return switch (claim.outcome().decision()) {
            case ACCEPTED -> acceptedTopic;
            case REVIEW -> reviewTopic;
            case REJECTED -> rejectedTopic;
        };
    }
}
