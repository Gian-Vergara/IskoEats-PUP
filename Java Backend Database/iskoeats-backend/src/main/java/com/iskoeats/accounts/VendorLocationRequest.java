package com.iskoeats.accounts;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record VendorLocationRequest(
    @NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double mapX,
    @NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double mapY
) {
}
