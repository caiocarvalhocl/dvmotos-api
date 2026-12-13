package com.dvmotos.shared;

import com.dvmotos.auth.JwtService;
import com.dvmotos.category.Category;
import com.dvmotos.category.CategoryRepository;
import com.dvmotos.client.Client;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.product.Product;
import com.dvmotos.product.ProductRepository;
import com.dvmotos.product.StockMovementRepository;
import com.dvmotos.serviceorder.ServiceOrder;
import com.dvmotos.serviceorder.ServiceOrderItem;
import com.dvmotos.serviceorder.ServiceOrderItemType;
import com.dvmotos.serviceorder.ServiceOrderRepository;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import com.dvmotos.vehicle.Vehicle;
import com.dvmotos.vehicle.VehicleRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ListQueryCountIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private ServiceOrderRepository serviceOrderRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private StockMovementRepository stockMovementRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private User admin;
    private Statistics statistics;

    @BeforeEach
    void setUp() {
        deleteData();
        admin = saveUser("admin");
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
    }

    @AfterEach
    void tearDown() {
        statistics.setStatisticsEnabled(false);
        deleteData();
    }

    @ParameterizedTest
    @CsvSource({ "/service-orders", "/clients", "/categories" })
    @DisplayName("o número de consultas da listagem não deve crescer com o número de linhas")
    void shouldNotIssueQueriesPerRow(String url) throws Exception {
        saveRow(1);
        long queriesForOneRow = countQueries(url, 1);

        for (int i = 2; i <= 5; i++) {
            saveRow(i);
        }

        assertThat(countQueries(url, 5)).isEqualTo(queriesForOneRow);
    }

    private long countQueries(String url, int rows) throws Exception {
        String token = jwtService.generateToken(admin);
        statistics.clear();
        mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(rows));
        return statistics.getPrepareStatementCount();
    }

    private void saveRow(int number) {
        Category category = categoryRepository.save(Category.builder().name("Categoria " + number).build());
        Product product = productRepository.save(Product.builder()
                .name("Produto " + number)
                .category(category)
                .salePrice(BigDecimal.TEN)
                .build());
        Client client = clientRepository.save(Client.builder().name("Cliente " + number).build());
        Vehicle vehicle = vehicleRepository.save(Vehicle.builder()
                .client(client)
                .licensePlate("QRY000" + number)
                .brand("Honda")
                .model("CG 160")
                .build());
        ServiceOrder order = ServiceOrder.builder()
                .client(client)
                .vehicle(vehicle)
                .user(saveUser("mechanic" + number))
                .build();
        order.getItems().add(ServiceOrderItem.builder()
                .serviceOrder(order)
                .type(ServiceOrderItemType.PART)
                .product(product)
                .description("Peça")
                .unitPrice(BigDecimal.TEN)
                .build());
        serviceOrderRepository.save(order);
    }

    private User saveUser(String name) {
        return userRepository.save(User.builder()
                .name(name)
                .email(name + "@query-count.com")
                .passwordHash("!")
                .role(Role.ADMIN)
                .build());
    }

    private void deleteData() {
        stockMovementRepository.deleteAll();
        serviceOrderRepository.deleteAll();
        vehicleRepository.deleteAll();
        clientRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        userRepository.deleteAll();
    }
}
