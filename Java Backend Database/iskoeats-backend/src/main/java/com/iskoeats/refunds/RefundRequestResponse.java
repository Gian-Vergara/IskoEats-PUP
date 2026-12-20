package com.iskoeats.refunds;

import java.time.Instant;

public record RefundRequestResponse(
    Long id,
    String customerName,
    String vendorName,
    String gcashNumber,
    String referenceNumber,
    String gcashName,
    String message,
    Instant createdAt,
    Instant expiresAt
) {
    public static RefundRequestResponse from(RefundRequest request) {
        return new RefundRequestResponse(
            request.getId(),
            request.getCustomerName(),
            request.getVendorName(),
            request.getGcashNumber(),
            request.getReferenceNumber(),
            request.getGcashName(),
            request.getMessage(),
            request.getCreatedAt(),
            request.getExpiresAt()
        );
    }
}
