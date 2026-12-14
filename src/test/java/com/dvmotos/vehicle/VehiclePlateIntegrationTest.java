package com.dvmotos.vehicle;

import com.dvmotos.auth.JwtService;
import com.dvmotos.client.Client;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.serviceorder.ServiceOrder;
import com.dvmotos.serviceorder.ServiceOrderRepository;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VehiclePlateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceOrderRepository serviceOrderRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User user;
    private Client client;

    @BeforeEach
    void setUp() {
        deleteVehicleData();
        user = userRepository.save(User.builder()
                .name("Plate Admin")
                .email("plate-admin@test.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.ADMIN)
                .active(true)
                .build());
        client = clientRepository.save(Client.builder().name("Cliente").build());
    }

    @AfterEach
    void tearDown() {
        deleteVehicleData();
        userRepository.delete(user);
    }

    @Test
    @DisplayName("deve salvar a placa sem hífen e em maiúsculas")
    void shouldStorePlateWithoutHyphen() throws Exception {
        createVehicle("abc-1234")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licensePlate").value("ABC1234"));
    }

    @Test
    @DisplayName("deve rejeitar criação de veículo com cliente inativo")
    void shouldRejectCreateVehicleWithInactiveClient() throws Exception {
        client = clientRepository.save(Client.builder().name("Cliente").active(false).build());

        mockMvc.perform(authorized(post("/vehicles"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehicleJson("ABC-1234", client.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("deve aceitar atualização do cadastro do veículo para o mesmo cliente inativo")
    void shouldAcceptUpdateVehicleWithSameInactiveClient() throws Exception {
        client = clientRepository.save(Client.builder().name("Cliente").active(false).build());
        Vehicle vehicle = saveVehicle("ABC-1234", "CG 160");

        mockMvc.perform(authorized(put("/vehicles/" + vehicle.getId()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehicleJson("ABC-1234", client.getId())))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("deve rejeitar a transferência do cadastro do veículo para outro cliente inativo")
    void shouldRejectTransferVehicleForInactiveClient() throws Exception {
        Client inactiveClient = clientRepository.save(Client.builder().name("Cliente").active(false).build());
        Vehicle vehicle = saveVehicle("ABC-1234", "CG 160");

        mockMvc.perform(authorized(put("/vehicles/" + vehicle.getId()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehicleJson("ABC-1234", inactiveClient.getId())))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({ "ABC-1234, ABC1234", "ABC1234, ABC-1234", "ABC1234, abc-1234" })
    @DisplayName("não deve cadastrar a mesma placa com e sem hífen")
    void shouldRejectSamePlateOnCreate(String first, String second) throws Exception {
        createVehicle(first).andExpect(status().isCreated());

        createVehicle(second).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("não deve editar um veículo para a placa de outro mudando o hífen")
    void shouldRejectSamePlateOnUpdate() throws Exception {
        saveVehicle("ABC1234", "CG 160");
        Vehicle other = saveVehicle("XYZ9876", "Biz 125");

        mockMvc.perform(authorized(put("/vehicles/" + other.getId()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehicleJson("ABC-1234")))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = { "ABC-1234", "ABC1234", "abc-1234" })
    @DisplayName("deve encontrar pela placa com e sem hífen")
    void shouldFindByPlateInBothForms(String plate) throws Exception {
        saveVehicle("ABC1234", "CG 160");

        mockMvc.perform(authorized(get("/vehicles/license-plate/" + plate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.licensePlate").value("ABC1234"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "ABC-1234", "ABC1234", "bc-12" })
    @DisplayName("a busca de veículos deve aceitar a placa com e sem hífen")
    void shouldSearchVehiclesByPlateInBothForms(String search) throws Exception {
        saveVehicle("ABC1234", "CG 160");
        saveVehicle("XYZ9876", "Biz 125");

        mockMvc.perform(authorized(get("/vehicles").param("search", search)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        mockMvc.perform(authorized(get("/vehicles").param("search", search).param("active", "true")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    @DisplayName("a busca deve manter o hífen ao procurar pelo modelo")
    void shouldKeepHyphenWhenSearchingByModel() throws Exception {
        saveVehicle("ABC1234", "MT-03");

        mockMvc.perform(authorized(get("/vehicles").param("search", "MT-03")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "ABC-1234", "ABC1234" })
    @DisplayName("a busca de ordens de serviço deve aceitar a placa com e sem hífen")
    void shouldSearchServiceOrdersByPlateInBothForms(String search) throws Exception {
        Vehicle vehicle = saveVehicle("ABC1234", "CG 160");
        serviceOrderRepository.save(ServiceOrder.builder()
                .client(client)
                .vehicle(vehicle)
                .user(user)
                .build());

        mockMvc.perform(authorized(get("/service-orders").param("search", search)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        mockMvc.perform(authorized(get("/service-orders").param("search", search).param("status", "OPEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    private void deleteVehicleData() {
        serviceOrderRepository.deleteAll();
        vehicleRepository.deleteAll();
        clientRepository.deleteAll();
    }

    private Vehicle saveVehicle(String plate, String model) {
        return vehicleRepository.save(Vehicle.builder()
                .client(client)
                .licensePlate(plate)
                .brand("Honda")
                .model(model)
                .build());
    }

    private ResultActions createVehicle(String plate) throws Exception {
        return mockMvc.perform(authorized(post("/vehicles"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehicleJson(plate)));
    }

    private String vehicleJson(String plate) {
        return this.vehicleJson(plate, client.getId());
    }

    private String vehicleJson(String plate, Long clientId) {
        return """
                {"clientId": %d, "licensePlate": "%s", "brand": "Honda", "model": "CG 160"}
                """.formatted(clientId, plate);
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + jwtService.generateToken(user));
    }
}
