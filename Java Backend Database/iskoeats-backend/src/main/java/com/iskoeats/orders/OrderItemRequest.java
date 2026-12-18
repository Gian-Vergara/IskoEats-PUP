package com.iskoeats.orders;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record OrderItemRequest(
    @NotNull(message = "Food item is required.")
    @Min(value = 1, message = "Food item is invalid.")
    Long foodId,
    @Min(value = 1, message = "Quantity must be at least one.")
    @Max(value = 99, message = "Quantity cannot exceed 99.")
    int quantity
) {
}
