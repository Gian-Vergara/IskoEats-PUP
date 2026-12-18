package com.iskoeats.orders;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public record CustomerOrderResponse(
    Long id,
    Long vendorId,
    String vendorName,
    String customerName,
    String gcashNumber,
    LocalDateTime pickupAt,
    Instant createdAt,
    String status,
    String proofFileName,
    List<OrderItemResponse> items
) {
    public static CustomerOrderResponse from(CustomerOrder order) {
        return new CustomerOrderResponse(
            order.getId(),
            order.getVendor() == null ? null : order.getVendor().getId(),
            order.getVendorName(),
            order.getCustomerName(),
            order.getGcashNumber(),
            order.getPickupAt(),
            order.getCreatedAt(),
            order.getStatus().name(),
            order.getProofFileName(),
            order.getItems().stream().map(OrderItemResponse::from).toList()
        );
    }
}
