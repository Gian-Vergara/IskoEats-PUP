package com.iskoeats.accounts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VendorProfileRequest(
    @NotBlank(message = "GCash number is required.")
    @Pattern(regexp = "09\\d{9}", message = "GCash number must be 11 digits starting with 09.")
    String gcashNumber
) {
}
