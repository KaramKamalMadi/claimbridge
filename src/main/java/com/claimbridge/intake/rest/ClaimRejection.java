package com.claimbridge.intake.rest;

import com.claimbridge.claim.Reason;
import java.util.List;
import java.util.UUID;

public record ClaimRejection(String error, UUID claimId, List<Reason> reasons) {
}
