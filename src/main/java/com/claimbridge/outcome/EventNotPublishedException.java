package com.claimbridge.outcome;

import java.util.UUID;

public class EventNotPublishedException extends RuntimeException {

    public EventNotPublishedException(UUID claimId, Throwable cause) {
        super("Event for claim " + claimId + " could not be published: " + cause.getMessage(), cause);
    }
}
