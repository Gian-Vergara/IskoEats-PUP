package com.iskoeats.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public record CustomerOrderBatchRequest(
    @NotNull(message = "Pickup time is required.")
    LocalDateTime pickupAt,
    @NotEmpty(message = "At least one vendor order is required.")
    List<@Valid VendorOrderRequest> orders
) {
}
