package com.iskoeats.accounts;

public record VendorProfileResponse(String gcashNumber) {
    public static VendorProfileResponse from(Account vendor) {
        return new VendorProfileResponse(vendor.getGcashNumber());
    }
}
