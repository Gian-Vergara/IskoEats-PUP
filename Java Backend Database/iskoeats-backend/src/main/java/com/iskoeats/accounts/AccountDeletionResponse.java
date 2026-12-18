package com.iskoeats.accounts;

import java.time.Instant;

public record AccountDeletionResponse(
    boolean deleted,
    Instant deletionScheduledAt,
    String message
) {
}
