package com.dvmotos.service;

import com.dvmotos.dto.request.ServiceOrderItemRequest;
import com.dvmotos.dto.request.ServiceOrderRequest;
import com.dvmotos.dto.request.StockMovementRequest;
import com.dvmotos.entity.Client;
import com.dvmotos.entity.MovementType;
import com.dvmotos.entity.Product;
import com.dvmotos.entity.Role;
import com.dvmotos.entity.ServiceOrderItemType;
import com.dvmotos.entity.User;
import com.dvmotos.entity.Vehicle;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.repository.ClientRepository;
import com.dvmotos.repository.ProductRepository;
import com.dvmotos.repository.ServiceOrderRepository;
import com.dvmotos.repository.StockMovementRepository;
import com.dvmotos.repository.UserRepository;
import com.dvmotos.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class StockConcurrencyTest {

    private static final int THREADS = 20;

    @Autowired
    private ProductService productService;

    @Autowired
    private ServiceOrderService serviceOrderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private StockMovementRepository stockMovementRepository;

    @Autowired
    private ServiceOrderRepository serviceOrderRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserRepository userRepository;

    private User user;
    private Client client;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        user = userRepository.save(User.builder()
                .name("Admin")
                .email("stock-concurrency@test.com")
                .passwordHash("hash")
                .role(Role.ADMIN)
                .active(true)
                .build());

        client = clientRepository.save(Client.builder()
                .name("Cliente Teste")
                .build());

        vehicle = vehicleRepository.save(Vehicle.builder()
                .client(client)
                .licensePlate("ABC1D23")
                .brand("Honda")
                .model("CG 160")
                .build());
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("entradas simultâneas somam todas as unidades")
    void concurrentEntriesShouldAddAllUnits() throws Exception {
        Product product = createProduct(100);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> productService.addStockMovement(product.getId(), movement(MovementType.IN, 1), user));

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(120, currentStock(product));
        assertEquals(THREADS, stockMovementRepository.count());
    }

    @Test
    @DisplayName("saídas simultâneas pela OS baixam todas as unidades")
    void concurrentServiceOrdersShouldDeductAllUnits() throws Exception {
        Product product = createProduct(100);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> serviceOrderService.create(orderWithOnePart(product.getId()), user));

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(80, currentStock(product));
        assertEquals(THREADS, stockMovementRepository.count());
    }

    @Test
    @DisplayName("saídas simultâneas pela OS nunca deixam o saldo negativo")
    void concurrentServiceOrdersShouldNeverGoNegative() throws Exception {
        Product product = createProduct(10);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> serviceOrderService.create(orderWithOnePart(product.getId()), user));

        failures.forEach(failure -> assertInstanceOf(BusinessException.class, failure));
        assertEquals(THREADS - 10, failures.size());
        assertEquals(0, currentStock(product));
        assertEquals(10, stockMovementRepository.count());
    }

    private List<Throwable> runConcurrently(int count, Runnable task) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                task.run();
                return null;
            }));
        }

        start.countDown();

        List<Throwable> failures = new ArrayList<>();
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (ExecutionException e) {
                failures.add(e.getCause());
            }
        }

        pool.shutdown();
        return failures;
    }

    private Product createProduct(int stock) {
        return productRepository.save(Product.builder()
                .name("Óleo 10W40")
                .salePrice(new BigDecimal("45.00"))
                .stockQuantity(stock)
                .minimumStock(0)
                .unit("UN")
                .active(true)
                .build());
    }

    private int currentStock(Product product) {
        return productRepository.findById(product.getId()).orElseThrow().getStockQuantity();
    }

    private StockMovementRequest movement(MovementType type, int quantity) {
        StockMovementRequest request = new StockMovementRequest();
        request.setType(type);
        request.setQuantity(quantity);
        request.setReason("Teste de concorrência");
        return request;
    }

    private ServiceOrderRequest orderWithOnePart(Long productId) {
        ServiceOrderItemRequest item = new ServiceOrderItemRequest();
        item.setType(ServiceOrderItemType.PART);
        item.setProductId(productId);
        item.setDescription("Óleo 10W40");
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("45.00"));

        ServiceOrderRequest request = new ServiceOrderRequest();
        request.setClientId(client.getId());
        request.setVehicleId(vehicle.getId());
        request.setItems(List.of(item));
        return request;
    }

    private void cleanDatabase() {
        serviceOrderRepository.deleteAll();
        stockMovementRepository.deleteAll();
        productRepository.deleteAll();
        vehicleRepository.deleteAll();
        clientRepository.deleteAll();
        userRepository.deleteAll();
    }
}
