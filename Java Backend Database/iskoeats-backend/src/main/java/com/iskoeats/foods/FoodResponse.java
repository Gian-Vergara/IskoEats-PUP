package com.iskoeats.foods;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record FoodResponse(
    Long id,
    Long vendorId,
    String stallName,
    String name,
    String desc,
    BigDecimal price,
    int stock,
    String image,
    List<String> allergens,
    boolean halal,
    boolean vegan,
    boolean on,
    Instant createdAt
) {
    static FoodResponse from(FoodItem food) {
        return new FoodResponse(
            food.getId(),
            food.getVendor().getId(),
            food.getVendor().getStallName(),
            food.getName(),
            food.getDesc(),
            food.getPrice(),
            food.getStock(),
            food.getImage(),
            food.getAllergens(),
            food.isHalal(),
            food.isVegan(),
            food.isAvailable(),
            food.getCreatedAt()
        );
    }
}
