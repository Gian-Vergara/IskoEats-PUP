package com.iskoeats.foods;

import java.time.Instant;

public record VendorFoodHistoryResponse(
    Long id,
    String action,
    String foodName,
    String detail,
    String vendorName,
    String stallName,
    Instant createdAt
) {
    static VendorFoodHistoryResponse from(VendorFoodHistory entry) {
        return new VendorFoodHistoryResponse(
            entry.getId(),
            entry.getAction(),
            entry.getFoodName(),
            entry.getDetail(),
            entry.getVendorName(),
            entry.getStallName(),
            entry.getCreatedAt()
        );
    }
}
