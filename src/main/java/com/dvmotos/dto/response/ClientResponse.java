package com.dvmotos.dto.response;

import com.dvmotos.entity.Client;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record ClientResponse(
        Long id,
        String name,
        String documentNumber,
        String phone,
        String email,
        String address,
        String city,
        String state,
        String zipCode,
        String notes,
        Boolean active,
        LocalDateTime createdAt,
        Integer totalVehicles) {

    public static ClientResponse fromEntity(Client client) {
        return ClientResponse.builder()
                .id(client.getId()).name(client.getName()).documentNumber(client.getDocumentNumber())
                .phone(client.getPhone()).email(client.getEmail()).address(client.getAddress())
                .city(client.getCity()).state(client.getState()).zipCode(client.getZipCode())
                .notes(client.getNotes()).active(client.getActive()).createdAt(client.getCreatedAt())
                .totalVehicles(client.getVehicles() != null ? client.getVehicles().size() : 0)
                .build();
    }
}
