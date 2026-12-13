package com.dvmotos.service;

import com.dvmotos.dto.request.VehicleRequest;
import com.dvmotos.entity.Client;
import com.dvmotos.entity.Vehicle;
import com.dvmotos.repository.ClientRepository;
import com.dvmotos.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private VehicleService vehicleService;

    private Client client;
    private Vehicle vehicle;
    private VehicleRequest vehicleRequest;

    @BeforeEach
    void setUp() {
        client = Client.builder().name("João da Silva").build();
        client.setId(1L);

        vehicle = Vehicle.builder()
                .client(client)
                .licensePlate("ABC1D23")
                .brand("Honda")
                .model("CG 160")
                .chassisNumber("9C2KC1670NR000001")
                .build();
        vehicle.setId(1L);

        vehicleRequest = VehicleRequest.builder()
                .clientId(1L)
                .licensePlate("ABC1D23")
                .brand("Honda")
                .model("CG 160")
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @ParameterizedTest
        @ValueSource(strings = { "", "   " })
        @DisplayName("deve gravar chassi em branco como nulo")
        void shouldSaveBlankChassisAsNull(String blank) {
            vehicleRequest = vehicleRequest.toBuilder().chassisNumber(blank).build();
            when(clientRepository.findById(1L)).thenReturn(Optional.of(client));
            when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));

            vehicleService.create(vehicleRequest);

            ArgumentCaptor<Vehicle> saved = ArgumentCaptor.forClass(Vehicle.class);
            verify(vehicleRepository).save(saved.capture());
            assertThat(saved.getValue().getChassisNumber()).isNull();
            verify(vehicleRepository, never()).existsByChassisNumber(any());
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @ParameterizedTest
        @ValueSource(strings = { "", "   " })
        @DisplayName("deve gravar chassi em branco como nulo ao atualizar")
        void shouldSaveBlankChassisAsNullOnUpdate(String blank) {
            vehicleRequest = vehicleRequest.toBuilder().chassisNumber(blank).build();
            when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
            when(clientRepository.findById(1L)).thenReturn(Optional.of(client));
            when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));

            vehicleService.update(1L, vehicleRequest);

            ArgumentCaptor<Vehicle> saved = ArgumentCaptor.forClass(Vehicle.class);
            verify(vehicleRepository).save(saved.capture());
            assertThat(saved.getValue().getChassisNumber()).isNull();
        }
    }
}
