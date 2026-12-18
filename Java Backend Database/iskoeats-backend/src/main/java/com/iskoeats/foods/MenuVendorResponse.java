package com.iskoeats.foods;

public record MenuVendorResponse(
    Long id,
    String stallName,
    String gcashNumber,
    Double mapX,
    Double mapY
) {
}
