package com.iskoeats.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record VendorOrderRequest(
    @NotNull(message = "Vendor is required.")
    @Positive(message = "Vendor is invalid.")
    Long vendorId,
    @NotEmpty(message = "Each vendor order must contain at least one item.")
    List<@Valid OrderItemRequest> items
) {
}
