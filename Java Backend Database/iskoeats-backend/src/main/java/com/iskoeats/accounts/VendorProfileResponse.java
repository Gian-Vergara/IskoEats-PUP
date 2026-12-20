package com.iskoeats.accounts;

public record VendorProfileResponse(
    String gcashNumber,
    String stallName,
    Integer stallNumber,
    String stallDescription,
    String openingHours
) {
    public static VendorProfileResponse from(Account vendor) {
        return new VendorProfileResponse(
            vendor.getGcashNumber(),
            vendor.getStallName(),
            vendor.getStallNumber(),
            vendor.getStallDescription(),
            vendor.getOpeningHours()
        );
    }
}
