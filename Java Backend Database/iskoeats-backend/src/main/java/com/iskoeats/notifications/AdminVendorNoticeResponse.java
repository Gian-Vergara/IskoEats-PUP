package com.iskoeats.notifications;

import java.time.Instant;

public record AdminVendorNoticeResponse(
    Long id,
    String message,
    Instant createdAt,
    Instant expiresAt
) {
    public static AdminVendorNoticeResponse from(AdminVendorNotice notice) {
        return new AdminVendorNoticeResponse(
            notice.getId(),
            notice.getMessage(),
            notice.getCreatedAt(),
            notice.getExpiresAt()
        );
    }
}
