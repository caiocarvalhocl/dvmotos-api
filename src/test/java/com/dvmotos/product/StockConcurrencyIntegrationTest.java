package com.dvmotos.product;

import com.dvmotos.IntegrationTest;
import com.dvmotos.client.Client;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.serviceorder.ServiceOrderItemRequest;
import com.dvmotos.serviceorder.ServiceOrderItemResponse;
import com.dvmotos.serviceorder.ServiceOrderItemType;
import com.dvmotos.serviceorder.ServiceOrderRequest;
import com.dvmotos.serviceorder.ServiceOrderResponse;
import com.dvmotos.serviceorder.ServiceOrderService;
import com.dvmotos.serviceorder.ServiceOrderStatus;
import com.dvmotos.vehicle.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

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

import static org.assertj.core.api.Assertions.assertThat;

class StockConcurrencyIntegrationTest extends IntegrationTest {

    private static final int THREADS = 20;

    @Autowired
    private ProductService productService;

    @Autowired
    private ServiceOrderService serviceOrderService;

    private Client client;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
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

    @Test
    @DisplayName("deve somar todas as unidades em entradas simultâneas")
    void shouldAddAllUnitsOnConcurrentEntries() throws Exception {
        Product product = createProduct(100);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> productService.addStockMovement(product.getId(), movement(MovementType.IN, 1), admin));

        assertThat(failures).isEmpty();
        assertThat(currentStock(product)).isEqualTo(120);
        assertThat(stockMovementRepository.count()).isEqualTo(THREADS);
    }

    @Test
    @DisplayName("deve baixar todas as unidades em saídas simultâneas pela OS")
    void shouldDeductAllUnitsOnConcurrentOrders() throws Exception {
        Product product = createProduct(100);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> serviceOrderService.create(orderWithOnePart(product.getId()), admin));

        assertThat(failures).isEmpty();
        assertThat(currentStock(product)).isEqualTo(80);
        assertThat(stockMovementRepository.count()).isEqualTo(THREADS);
    }

    @Test
    @DisplayName("deve preservar a ordem dos itens em criações simultâneas com peças em ordem inversa")
    void shouldKeepItemOrderWithReversedParts() throws Exception {
        Product first = createProduct(100);
        Product second = createProduct(100);
        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(THREADS, () -> {
            List<Long> productIds = calls.getAndIncrement() % 2 == 0
                    ? List.of(first.getId(), second.getId())
                    : List.of(second.getId(), first.getId());
            ServiceOrderResponse order = serviceOrderService.create(orderWithParts(productIds), admin);
            assertThat(order.items().stream().map(ServiceOrderItemResponse::productId).toList()).isEqualTo(productIds);
        });

        assertThat(failures).isEmpty();
        assertThat(currentStock(first)).isEqualTo(100 - THREADS);
        assertThat(currentStock(second)).isEqualTo(100 - THREADS);
        assertThat(stockMovementRepository.count()).isEqualTo(2 * THREADS);
    }

    @Test
    @DisplayName("deve movimentar o estoque em cancelamento e criação simultâneos com peças em ordem inversa")
    void shouldMoveStockOnConcurrentCancellationAndCreation() throws Exception {
        Product first = createProduct(100);
        Product second = createProduct(100);
        ServiceOrderRequest reversedOrder = orderWithParts(List.of(second.getId(), first.getId()));
        List<Long> orderIds = Stream.generate(() -> serviceOrderService.create(reversedOrder, admin).id())
                .limit(THREADS / 2)
                .toList();
        ServiceOrderRequest newOrder = orderWithParts(List.of(first.getId(), second.getId()));
        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(THREADS, () -> {
            int call = calls.getAndIncrement();
            if (call % 2 == 0) {
                ServiceOrderResponse cancelled = serviceOrderService.changeStatus(
                        orderIds.get(call / 2), ServiceOrderStatus.CANCELLED, admin);
                assertThat(cancelled.status()).isEqualTo(ServiceOrderStatus.CANCELLED);
            } else {
                serviceOrderService.create(newOrder, admin);
            }
        });

        assertThat(failures).isEmpty();
        assertThat(currentStock(first)).isEqualTo(100 - THREADS / 2);
        assertThat(currentStock(second)).isEqualTo(100 - THREADS / 2);
        assertThat(stockMovementRepository.count()).isEqualTo(3 * THREADS);
    }

    @Test
    @DisplayName("não deve deixar o saldo negativo em saídas simultâneas pela OS")
    void shouldNeverGoNegativeOnConcurrentOrders() throws Exception {
        Product product = createProduct(10);

        List<Throwable> failures = runConcurrently(THREADS,
                () -> serviceOrderService.create(orderWithOnePart(product.getId()), admin));

        assertThat(failures).allSatisfy(failure -> assertThat(failure).isInstanceOf(BusinessException.class));
        assertThat(failures).hasSize(THREADS - 10);
        assertThat(currentStock(product)).isEqualTo(0);
        assertThat(stockMovementRepository.count()).isEqualTo(10);
    }

    @Test
    @DisplayName("deve permitir apenas um cancelamento simultâneo de OS")
    void shouldRefundOnceOnConcurrentCancellations() throws Exception {
        Product product = createProduct(100);
        Long orderId = serviceOrderService.create(orderWithOnePart(product.getId()), admin).id();

        List<Throwable> failures = runConcurrently(6,
                () -> serviceOrderService.changeStatus(orderId, ServiceOrderStatus.CANCELLED, admin));

        assertThat(failures).hasSize(5);
        assertThat(failures).allSatisfy(failure -> assertThat(failure).isInstanceOf(BusinessException.class));
        assertThat(currentStock(product)).isEqualTo(100);
        assertThat(stockMovementRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("deve estornar uma única vez em remoções simultâneas do mesmo item")
    void shouldRefundOnceOnConcurrentItemRemovals() throws Exception {
        Product product = createProduct(100);

        ServiceOrderResponse orderResponse = serviceOrderService.create(orderWithOnePart(product.getId()), admin);
        Long orderId = orderResponse.id();
        Long itemId = orderResponse.items().get(0).id();

        List<Throwable> failures = runConcurrently(6,
                () -> serviceOrderService.removeItem(orderId, itemId, admin));

        assertThat(failures).hasSize(5);
        assertThat(failures).allSatisfy(failure -> assertThat(failure).isInstanceOf(ResourceNotFoundException.class));
        assertThat(currentStock(product)).isEqualTo(100);
        assertThat(stockMovementRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("deve permitir apenas uma operação ao completar e cancelar a mesma OS simultaneamente")
    void shouldAllowOnlyOneOfCompleteAndCancel() throws Exception {
        Product product = createProduct(100);

        ServiceOrderResponse orderResponse = serviceOrderService.create(orderWithOnePart(product.getId()), admin);
        Long orderId = orderResponse.id();

        serviceOrderService.changeStatus(orderId, ServiceOrderStatus.IN_PROGRESS, admin);

        AtomicInteger calls = new AtomicInteger();

        List<Throwable> failures = runConcurrently(6,
                () -> {
                    ServiceOrderStatus target = calls.getAndIncrement() % 2 == 0 ? ServiceOrderStatus.COMPLETED
                            : ServiceOrderStatus.CANCELLED;
                    serviceOrderService.changeStatus(orderId, target, admin);
                });

        assertThat(failures).hasSize(5);
        assertThat(failures).allSatisfy(failure -> assertThat(failure).isInstanceOf(BusinessException.class));
        if (currentStock(product) == 99) {
            assertThat(serviceOrderService.findById(orderId).status()).isEqualTo(ServiceOrderStatus.COMPLETED);
            assertThat(stockMovementRepository.count()).isEqualTo(1);
        } else {
            assertThat(currentStock(product)).isEqualTo(100);
            assertThat(serviceOrderService.findById(orderId).status()).isEqualTo(ServiceOrderStatus.CANCELLED);
            assertThat(stockMovementRepository.count()).isEqualTo(2);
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
        return StockMovementRequest.builder()
                .type(type)
                .quantity(quantity)
                .reason("Teste de concorrência")
                .build();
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
}
