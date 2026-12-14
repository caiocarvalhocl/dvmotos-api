package com.dvmotos;

import com.dvmotos.auth.JwtService;
import com.dvmotos.category.CategoryRepository;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.product.ProductRepository;
import com.dvmotos.product.StockMovementRepository;
import com.dvmotos.serviceorder.ServiceOrderRepository;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import com.dvmotos.vehicle.VehicleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    protected static final String PASSWORD = "secret123";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected ClientRepository clientRepository;

    @Autowired
    protected VehicleRepository vehicleRepository;

    @Autowired
    protected CategoryRepository categoryRepository;

    @Autowired
    protected ProductRepository productRepository;

    @Autowired
    protected StockMovementRepository stockMovementRepository;

    @Autowired
    protected ServiceOrderRepository serviceOrderRepository;

    protected User admin;

    @BeforeEach
    void resetDatabase() {
        cleanDatabase();
        admin = createUser("admin@test.com", Role.ADMIN);
    }

    @AfterEach
    void cleanDatabase() {
        stockMovementRepository.deleteAll();
        serviceOrderRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        vehicleRepository.deleteAll();
        clientRepository.deleteAll();
        userRepository.deleteAll();
    }

    protected User createUser(String email, Role role) {
        return userRepository.save(User.builder()
                .name(email)
                .email(email)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .role(role)
                .active(true)
                .build());
    }

    protected String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    protected MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", bearer(admin));
    }
}
