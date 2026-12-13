package com.dvmotos.dto.request;

import com.dvmotos.entity.ServiceOrderItemType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import lombok.Builder;

@Builder(toBuilder = true)
public record ServiceOrderItemRequest(
        @NotNull(message = "Tipo é obrigatório")
        ServiceOrderItemType type,
        Long productId,
        @NotBlank(message = "Descrição é obrigatória")
        @Size(max = 255, message = "Descrição deve ter no máximo 255 caracteres")
        String description,
        @NotNull(message = "Quantidade é obrigatória")
        @Min(value = 1, message = "Quantidade deve ser no mínimo 1")
        Integer quantity,
        @NotNull(message = "Preço unitário é obrigatório")
        @DecimalMin(value = "0.01", message = "Preço unitário deve ser maior que zero")
        BigDecimal unitPrice) {

    public ServiceOrderItemRequest {
        quantity = quantity == null ? 1 : quantity;
    }
}
