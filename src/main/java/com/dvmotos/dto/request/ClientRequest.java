package com.dvmotos.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder(toBuilder = true)
public record ClientRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 150, message = "Name must have at most 150 characters")
        String name,
        @Size(max = 18)
        String documentNumber,
        @Size(max = 20)
        String phone,
        @Email(message = "Invalid email")
        @Size(max = 150)
        String email,
        @Size(max = 255)
        String address,
        @Size(max = 100)
        String city,
        @Size(max = 2)
        String state,
        @Size(max = 10)
        String zipCode,
        String notes) {

    public ClientRequest {
        documentNumber = documentNumber == null || documentNumber.isBlank() ? null : documentNumber;
    }
}
