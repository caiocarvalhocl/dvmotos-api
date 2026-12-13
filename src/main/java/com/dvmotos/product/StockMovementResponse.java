package com.dvmotos.product;

import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record StockMovementResponse(
        Long id,
        Long productId,
        String productName,
        MovementType type,
        Integer quantity,
        Integer previousQuantity,
        Integer newQuantity,
        String reason,
        String userName,
        LocalDateTime createdAt) {

    public static StockMovementResponse fromEntity(StockMovement movement) {
        return StockMovementResponse.builder()
                .id(movement.getId())
                .productId(movement.getProduct().getId())
                .productName(movement.getProduct().getName())
                .type(movement.getType())
                .quantity(movement.getQuantity())
                .previousQuantity(movement.getPreviousQuantity())
                .newQuantity(movement.getNewQuantity())
                .reason(movement.getReason())
                .userName(movement.getUser() != null ? movement.getUser().getName() : null)
                .createdAt(movement.getCreatedAt())
                .build();
    }
}
