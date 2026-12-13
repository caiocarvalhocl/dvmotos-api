package com.dvmotos.user;

import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record UserResponse(
        Long id,
        String name,
        String email,
        Role role,
        Boolean active,
        LocalDateTime createdAt) {

    public static UserResponse fromEntity(User user) {
        return UserResponse.builder()
                .id(user.getId()).name(user.getName()).email(user.getEmail())
                .role(user.getRole()).active(user.getActive()).createdAt(user.getCreatedAt())
                .build();
    }
}
