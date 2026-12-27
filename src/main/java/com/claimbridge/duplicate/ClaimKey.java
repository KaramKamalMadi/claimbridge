package com.claimbridge.duplicate;

import java.util.UUID;

public record ClaimKey(UUID claimId, boolean confirmed) {
}
