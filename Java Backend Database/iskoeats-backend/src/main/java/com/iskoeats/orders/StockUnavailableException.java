package com.iskoeats.orders;

public class StockUnavailableException extends RuntimeException {
    private final Long vendorId;

    public StockUnavailableException(Long vendorId, String message) {
        super(message);
        this.vendorId = vendorId;
    }

    public Long getVendorId() {
        return vendorId;
    }
}
