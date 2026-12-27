package com.claimbridge.claim;

import java.util.List;

public record Outcome(Decision decision, List<Reason> reasons) {

    public Outcome {
        reasons = List.copyOf(reasons);
    }

    public static Outcome accepted() {
        return new Outcome(Decision.ACCEPTED, List.of());
    }

    public static Outcome review(List<Reason> reasons) {
        return new Outcome(Decision.REVIEW, reasons);
    }

    public static Outcome rejected(List<Reason> reasons) {
        return new Outcome(Decision.REJECTED, reasons);
    }
}
