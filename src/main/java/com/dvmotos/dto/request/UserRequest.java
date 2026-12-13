package com.dvmotos.dto.request;

import java.util.Locale;

import com.dvmotos.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder(toBuilder = true)
public record UserRequest(
        @NotBlank(message = "Name is required")
        @Size(min = 3, max = 100, message = "Name must be between 3 and 100 characters")
        String name,
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email")
        String email,
        @Size(min = 6, message = "Password must be at least 6 characters")
        String password,
        Role role) {

    public UserRequest {
        email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
    }
}
