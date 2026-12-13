package com.dvmotos.dto.request;

import java.util.Locale;

import com.dvmotos.entity.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder(toBuilder = true)
public record UserUpdateRequest(
        @NotBlank
        String name,
        @NotBlank
        @Email
        String email,
        Role role) {

    public UserUpdateRequest {
        email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
    }
}
