package com.claimbridge.intake.rest;

import java.util.UUID;

public record ClaimReceipt(UUID claimId, String correlationId) {
}
