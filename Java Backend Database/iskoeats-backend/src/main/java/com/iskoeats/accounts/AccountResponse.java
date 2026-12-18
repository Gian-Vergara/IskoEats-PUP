package com.iskoeats.accounts;

import java.time.Instant;

public record AccountResponse(
    Long id,
    String name,
    String email,
    String role,
    String studentNumber,
    String stallName,
    String status,
    Instant createdAt,
    Instant deletionScheduledAt
) {
    public static AccountResponse from(Account account) {
        return new AccountResponse(
            account.getId(),
            account.getName(),
            account.getEmail(),
            account.getRole().name(),
            account.getStudentNumber(),
            account.getStallName(),
            account.getStatus(),
            account.getCreatedAt(),
            account.getDeletionScheduledAt()
        );
    }
}
