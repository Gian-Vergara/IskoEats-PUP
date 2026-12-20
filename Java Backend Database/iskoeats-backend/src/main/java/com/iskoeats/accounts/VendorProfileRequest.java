package com.iskoeats.accounts;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VendorProfileRequest(
    @NotBlank(message = "GCash number is required.")
    @Pattern(regexp = "09\\d{9}", message = "GCash number must be 11 digits starting with 09.")
    String gcashNumber,
    @Size(max = 30, message = "Stall name must be at most 30 characters.")
    @Pattern(regexp = ".*\\S.*", message = "Stall name cannot be blank.")
    String stallName,
    @Min(value = 1, message = "Stall number must be from 1 to 31.")
    @Max(value = 31, message = "Stall number must be from 1 to 31.")
    Integer stallNumber,
    @Size(max = 39, message = "Stall description must be at most 39 characters.")
    String stallDescription,
    @Size(max = 40, message = "Opening hours must be at most 40 characters.")
    @Pattern(regexp = ".*\\S.*", message = "Opening hours cannot be blank.")
    String openingHours
) {
    public VendorProfileRequest(String gcashNumber) {
        this(gcashNumber, null, null, null, null);
    }
}
