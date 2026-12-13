package com.dvmotos.client;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.Locale;

@Builder(toBuilder = true)
public record ClientRequest(
        @NotBlank(message = "Name is required") @Size(max = 150, message = "Name must have at most 150 characters") String name,
        @Size(max = 18) String documentNumber,
        @Size(max = 20) String phone,
        @Email(message = "Invalid email") @Size(max = 150) String email,
        @Size(max = 255) String address,
        @Size(max = 100) String city,
        @Size(max = 2) String state,
        @Size(max = 10) String zipCode,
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
