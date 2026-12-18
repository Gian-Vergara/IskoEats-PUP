package com.iskoeats.orders;

import java.math.BigDecimal;

public record OrderItemResponse(
    Long foodId,
    String foodName,
    BigDecimal unitPrice,
    int quantity
) {
    public static OrderItemResponse from(CustomerOrderItem item) {
        return new OrderItemResponse(
            item.getFoodId(),
            item.getFoodName(),
            item.getUnitPrice(),
            item.getQuantity()
        );
    }
}
