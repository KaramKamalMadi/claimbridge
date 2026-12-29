package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claimbridge.events")
public record EventProperties(String acceptedTopic, String reviewTopic, String rejectedTopic) {

    public String topicFor(Claim claim) {
        return switch (claim.outcome().decision()) {
            case ACCEPTED -> acceptedTopic;
            case REVIEW -> reviewTopic;
            case REJECTED -> rejectedTopic;
        };
    }
}
