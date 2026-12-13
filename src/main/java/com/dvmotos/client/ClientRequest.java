package com.dvmotos.client;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.Locale;

@Builder(toBuilder = true)
public record ClientRequest(
        @NotBlank(message = "Nome é obrigatório") @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres") String name,
        @Size(max = 18, message = "Documento deve ter no máximo 18 caracteres") String documentNumber,
        @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres") String phone,
        @Email(message = "E-mail inválido") @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres") String email,
        @Size(max = 255, message = "Endereço deve ter no máximo 255 caracteres") String address,
        @Size(max = 100, message = "Cidade deve ter no máximo 100 caracteres") String city,
        @Size(max = 2, message = "Estado deve ter no máximo 2 caracteres") String state,
        @Size(max = 10, message = "CEP deve ter no máximo 10 caracteres") String zipCode,
        String notes) {

    public ClientRequest {
        documentNumber = normalizeDocument(documentNumber);
    }

    private static String normalizeDocument(String document) {
        if (document == null || document.isBlank()) {
            return null;
        }
        String characters = document.replaceAll("[./ -]", "");
        if (characters.matches("\\d{11}")) {
            return characters.replaceFirst("(.{3})(.{3})(.{3})(.{2})", "$1.$2.$3-$4");
        }
        if (characters.matches("[A-Za-z0-9]{12}\\d{2}")) {
            return characters.toUpperCase(Locale.ROOT)
                    .replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
        }
        return document;
    }
}
