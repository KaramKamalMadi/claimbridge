package com.claimbridge.intake.batch;

import com.claimbridge.claim.Decision;

public record BatchCounts(int read, int accepted, int review, int rejected, int duplicate, int deadLettered) {

    static BatchCounts none() {
        return new BatchCounts(0, 0, 0, 0, 0, 0);
    }

    BatchCounts withDecision(Decision decision) {
        return switch (decision) {
            case ACCEPTED -> new BatchCounts(read + 1, accepted + 1, review, rejected, duplicate, deadLettered);
            case REVIEW -> new BatchCounts(read + 1, accepted, review + 1, rejected, duplicate, deadLettered);
            case REJECTED -> new BatchCounts(read + 1, accepted, review, rejected + 1, duplicate, deadLettered);
        };
    }

    BatchCounts withDuplicate() {
        return new BatchCounts(read + 1, accepted, review, rejected, duplicate + 1, deadLettered);
    }

    BatchCounts withDeadLetter() {
        return new BatchCounts(read + 1, accepted, review, rejected, duplicate, deadLettered + 1);
    }
}
