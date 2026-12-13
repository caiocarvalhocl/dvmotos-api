package com.dvmotos.dto.response;

import com.dvmotos.entity.ServiceOrderItem;
import com.dvmotos.entity.ServiceOrderItemType;

import java.math.BigDecimal;
import lombok.Builder;

@Builder
public record ServiceOrderItemResponse(
        Long id,
        ServiceOrderItemType type,
        Long productId,
        String productName,
        String description,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice) {

    public static ServiceOrderItemResponse fromEntity(ServiceOrderItem item) {
        return ServiceOrderItemResponse.builder()
                .id(item.getId())
                .type(item.getType())
                .productId(item.getProduct() != null ? item.getProduct().getId() : null)
                .productName(item.getProduct() != null ? item.getProduct().getName() : null)
                .description(item.getDescription())
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .totalPrice(item.getTotalPrice())
                .build();
    }
}
