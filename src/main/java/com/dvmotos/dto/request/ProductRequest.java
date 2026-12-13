package com.dvmotos.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import lombok.Builder;

@Builder(toBuilder = true)
public record ProductRequest(
        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
        String name,
        @Size(max = 500, message = "Descrição deve ter no máximo 500 caracteres")
        String description,
        @Size(max = 50, message = "Código de barras deve ter no máximo 50 caracteres")
        String barcode,
        Long categoryId,
        @DecimalMin(value = "0.00", message = "Preço de custo deve ser positivo")
        BigDecimal costPrice,
        @NotNull(message = "Preço de venda é obrigatório")
        @DecimalMin(value = "0.01", message = "Preço de venda deve ser maior que zero")
        BigDecimal salePrice,
        @NotNull(message = "Quantidade em estoque é obrigatória")
        @Min(value = 0, message = "Quantidade não pode ser negativa")
        Integer stockQuantity,
        @Min(value = 0, message = "Estoque mínimo não pode ser negativo")
        Integer minimumStock,
        @Size(max = 10, message = "Unidade deve ter no máximo 10 caracteres")
        String unit) {

    public ProductRequest {
        barcode = barcode == null || barcode.isBlank() ? null : barcode;
        minimumStock = minimumStock == null ? 0 : minimumStock;
        unit = unit == null ? "UN" : unit;
    }
}
