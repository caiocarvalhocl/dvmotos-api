package com.dvmotos.product;

import com.dvmotos.client.Client;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.serviceorder.ServiceOrderItemRequest;
import com.dvmotos.serviceorder.ServiceOrderItemResponse;
import com.dvmotos.serviceorder.ServiceOrderItemType;
import com.dvmotos.serviceorder.ServiceOrderRepository;
import com.dvmotos.serviceorder.ServiceOrderRequest;
import com.dvmotos.serviceorder.ServiceOrderResponse;
import com.dvmotos.serviceorder.ServiceOrderService;
import com.dvmotos.serviceorder.ServiceOrderStatus;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import com.dvmotos.vehicle.Vehicle;
import com.dvmotos.vehicle.VehicleRepository;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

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
    @DisplayName("criações simultâneas com peças em ordem inversa preservam a ordem dos itens")
    void concurrentServiceOrdersWithReversedParts() throws Exception {
        Product first = createProduct(100);
        Product second = createProduct(100);
        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(THREADS, () -> {
            List<Long> productIds = calls.getAndIncrement() % 2 == 0
                    ? List.of(first.getId(), second.getId())
                    : List.of(second.getId(), first.getId());
            ServiceOrderResponse order = serviceOrderService.create(orderWithParts(productIds), user);
            assertEquals(productIds, order.items().stream().map(ServiceOrderItemResponse::productId).toList());
        });

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(100 - THREADS, currentStock(first));
        assertEquals(100 - THREADS, currentStock(second));
        assertEquals(2 * THREADS, stockMovementRepository.count());
    }

    @Test
    @DisplayName("cancelamento e criação simultâneos com peças em ordem inversa movimentam o estoque")
    void concurrentCancellationAndCreationWithReversedParts() throws Exception {
        Product first = createProduct(100);
        Product second = createProduct(100);
        ServiceOrderRequest reversedOrder = orderWithParts(List.of(second.getId(), first.getId()));
        List<Long> orderIds = Stream.generate(() -> serviceOrderService.create(reversedOrder, user).id())
                .limit(THREADS / 2)
                .toList();
        ServiceOrderRequest newOrder = orderWithParts(List.of(first.getId(), second.getId()));
        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(THREADS, () -> {
            int call = calls.getAndIncrement();
            if (call % 2 == 0) {
                ServiceOrderResponse cancelled = serviceOrderService.changeStatus(
                        orderIds.get(call / 2), ServiceOrderStatus.CANCELLED, user);
                assertEquals(ServiceOrderStatus.CANCELLED, cancelled.status());
            } else {
                serviceOrderService.create(newOrder, user);
            }
        });

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(100 - THREADS / 2, currentStock(first));
        assertEquals(100 - THREADS / 2, currentStock(second));
        assertEquals(3 * THREADS, stockMovementRepository.count());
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

    @Test
    @DisplayName("apenas um cancelamento simultâneo de OS é permitido")
    void concurrentCancellationsShouldRefundOnce() throws Exception {
        Product product = createProduct(100);
        Long orderId = serviceOrderService.create(orderWithOnePart(product.getId()), user).id();

        List<Throwable> failures = runConcurrently(6,
                () -> serviceOrderService.changeStatus(orderId, ServiceOrderStatus.CANCELLED, user));

        assertEquals(5, failures.size(), failures.toString());
        failures.forEach(failure -> assertInstanceOf(BusinessException.class, failure));
        assertEquals(100, currentStock(product));
        assertEquals(2, stockMovementRepository.count());
    }

    @Test
    @DisplayName("remoções simultâneas do mesmo item estornam uma única vez")
    void concurrentRemovingItem() throws Exception {
        Product product = createProduct(100);

        ServiceOrderResponse orderResponse = serviceOrderService.create(orderWithOnePart(product.getId()), user);
        Long orderId = orderResponse.id();
        Long itemId = orderResponse.items().get(0).id();

        List<Throwable> failures = runConcurrently(6,
                () -> serviceOrderService.removeItem(orderId, itemId, user));

        assertEquals(5, failures.size(), failures.toString());
        failures.forEach(failure -> assertInstanceOf(ResourceNotFoundException.class, failure));
        assertEquals(100, currentStock(product));
        assertEquals(2, stockMovementRepository.count());
    }

    @Test
    @DisplayName("Completar e cancelar a mesma ordem simultaneamente deve permitir que apenas uma operação seja bem-sucedida")
    void concurrentCompleteAndCancel() throws Exception {
        Product product = createProduct(100);

        ServiceOrderResponse orderResponse = serviceOrderService.create(orderWithOnePart(product.getId()), user);
        Long orderId = orderResponse.id();

        serviceOrderService.changeStatus(orderId, ServiceOrderStatus.IN_PROGRESS, user);

        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(6,
                () -> {
                    ServiceOrderStatus target = calls.getAndIncrement() % 2 == 0 ? ServiceOrderStatus.COMPLETED
                            : ServiceOrderStatus.CANCELLED;
                    serviceOrderService.changeStatus(orderId, target, user);
                });

        assertEquals(5, failures.size(), failures.toString());
        failures.forEach(failure -> assertInstanceOf(BusinessException.class, failure));
        if (currentStock(product) == 99) {
            assertEquals(ServiceOrderStatus.COMPLETED, serviceOrderService.findById(orderId).status());
            assertEquals(1, stockMovementRepository.count());
        } else {
            assertEquals(100, currentStock(product));
            assertEquals(ServiceOrderStatus.CANCELLED, serviceOrderService.findById(orderId).status());
            assertEquals(2, stockMovementRepository.count());
        }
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
        StockMovementRequest request = StockMovementRequest.builder()
                .type(type)
                .quantity(quantity)
                .reason("Teste de concorrência")
                .build();
        return request;
    }

    private ServiceOrderRequest orderWithOnePart(Long productId) {
        return orderWithParts(List.of(productId));
    }

    private ServiceOrderRequest orderWithParts(List<Long> productIds) {
        List<ServiceOrderItemRequest> items = productIds.stream()
                .map(productId -> ServiceOrderItemRequest.builder()
                        .type(ServiceOrderItemType.PART)
                        .productId(productId)
                        .description("Óleo 10W40")
                        .quantity(1)
                        .unitPrice(new BigDecimal("45.00"))
                        .build())
                .toList();

        return ServiceOrderRequest.builder()
                .clientId(client.getId())
                .vehicleId(vehicle.getId())
                .items(items)
                .build();
    }

    private void cleanDatabase() {
        stockMovementRepository.deleteAll();
        serviceOrderRepository.deleteAll();
        productRepository.deleteAll();
        vehicleRepository.deleteAll();
        clientRepository.deleteAll();
        userRepository.deleteAll();
    }
}
