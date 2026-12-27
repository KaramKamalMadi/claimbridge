package com.claimbridge.duplicate;

import java.util.UUID;

public record ReceivedClaim(UUID claimId, boolean confirmed) {
}
