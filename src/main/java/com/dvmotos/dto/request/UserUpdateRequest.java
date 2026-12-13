package com.dvmotos.dto.request;

import java.util.Locale;

import com.dvmotos.entity.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateRequest {
    @NotBlank
    private String name;
    @NotBlank
    @Email
    private String email;
    private Role role;

    public void setEmail(String email) {
        this.email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
    }
}
