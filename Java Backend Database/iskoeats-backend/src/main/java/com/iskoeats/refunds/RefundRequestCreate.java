package com.iskoeats.refunds;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RefundRequestCreate(
    @NotNull(message = "The stall is required.")
    Long vendorId,
    @NotBlank(message = "GCash reference number is required.")
    @Size(max = 50, message = "GCash reference number must be 50 characters or fewer.")
    String referenceNumber,
    @NotBlank(message = "GCash number is required.")
    @Pattern(regexp = "09\\d{9}", message = "Enter a valid 11-digit GCash number starting with 09.")
    String gcashNumber,
    @Size(max = 100, message = "GCash name must be 100 characters or fewer.")
    String gcashName,
    @Size(max = 1000, message = "Message must be 1000 characters or fewer.")
    String message
) {
}
