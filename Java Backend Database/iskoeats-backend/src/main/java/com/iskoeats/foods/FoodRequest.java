package com.iskoeats.foods;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record FoodRequest(
    @NotBlank @Size(max = 25) String name,
    @NotBlank @Size(max = 46) String desc,
    @NotNull @DecimalMin("0.01") @DecimalMax("99999999.99") @Digits(integer = 8, fraction = 2)
    BigDecimal price,
    @Min(0) @Max(FoodRequest.MAX_STOCK) int stock,
    @NotBlank
    @Size(max = 3500000)
    @Pattern(regexp = "^data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/]+={0,2}$")
    String image,
    @NotNull @Size(max = 13) List<@NotBlank @Size(max = 30) String> allergens,
    boolean halal,
    boolean vegan,
    boolean on
) {
    public static final int MAX_STOCK = 9999;
}
