package com.dvmotos.serviceorder;

import com.dvmotos.category.CategoryRepository;
import com.dvmotos.client.Client;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.product.MovementType;
import com.dvmotos.product.Product;
import com.dvmotos.product.ProductRepository;
import com.dvmotos.product.ProductService;
import com.dvmotos.product.StockMovement;
import com.dvmotos.product.StockMovementRepository;
import com.dvmotos.user.User;
import com.dvmotos.vehicle.Vehicle;
import com.dvmotos.vehicle.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServiceOrderServiceTest {

    @Mock
    private ServiceOrderRepository serviceOrderRepository;

    @Mock
    private ServiceOrderItemRepository serviceOrderItemRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    private ServiceOrderService serviceOrderService;

    private User user;
    private Client client;
    private Vehicle vehicle;
    private Product product;
    private ServiceOrder order;

    @BeforeEach
    void setUp() {
        ProductService productService = new ProductService(productRepository, categoryRepository,
                stockMovementRepository);
        serviceOrderService = new ServiceOrderService(serviceOrderRepository, serviceOrderItemRepository,
                clientRepository, vehicleRepository, productRepository, productService);

        user = User.builder().name("Admin").build();
        user.setId(1L);

        client = client(1L, true);
        vehicle = vehicle(1L, client, true);

        product = Product.builder()
                .name("Óleo Motor 10W40")
                .salePrice(new BigDecimal("45.00"))
                .stockQuantity(50)
                .active(true)
                .build();
        product.setId(1L);

        order = ServiceOrder.builder()
                .client(client)
                .vehicle(vehicle)
                .user(user)
                .build();
        order.setId(1L);
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("deve abrir OS com os totais calculados e baixar o estoque da peça")
        void shouldCreateOrderWithTotalsAndDeductStock() {
            stubClientAndVehicle(client, vehicle);
            stubSave();
            when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));
            when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(i -> i.getArgument(0));

            ServiceOrderResponse result = serviceOrderService.create(
                    request(1L, 1L, new BigDecimal("10.00"), partItem(1L, 2), serviceItem()), user);

            assertThat(result.status()).isEqualTo(ServiceOrderStatus.OPEN);
            assertThat(result.partsAmount()).isEqualByComparingTo("90.00");
            assertThat(result.servicesAmount()).isEqualByComparingTo("80.00");
            assertThat(result.totalAmount()).isEqualByComparingTo("160.00");
            ArgumentCaptor<ServiceOrder> savedOrder = ArgumentCaptor.forClass(ServiceOrder.class);
            verify(serviceOrderRepository, times(2)).save(savedOrder.capture());
            assertStockMovement(MovementType.OUT, 2, savedOrder.getValue());
        }

        @Test
        @DisplayName("não deve mexer no estoque com serviço ou peça sem produto")
        void shouldNotTouchStockWithoutProduct() {
            stubClientAndVehicle(client, vehicle);
            stubSave();

            serviceOrderService.create(request(1L, 1L, null, partItem(null, 1), serviceItem()), user);

            verifyNoInteractions(productRepository, stockMovementRepository);
        }

        @Test
        @DisplayName("deve recusar cliente inativo")
        void shouldRejectInactiveClient() {
            client.setActive(false);
            when(clientRepository.findById(1L)).thenReturn(Optional.of(client));

            assertThatThrownBy(() -> serviceOrderService.create(request(1L, 1L, null), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("cliente inativo");

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve recusar veículo inativo")
        void shouldRejectInactiveVehicle() {
            vehicle.setActive(false);
            stubClientAndVehicle(client, vehicle);

            assertThatThrownBy(() -> serviceOrderService.create(request(1L, 1L, null), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("veículo inativo");

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve recusar veículo de outro cliente")
        void shouldRejectVehicleFromAnotherClient() {
            stubClientAndVehicle(client, vehicle(2L, client(2L, true), true));

            assertThatThrownBy(() -> serviceOrderService.create(request(1L, 2L, null), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("não pertence");

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve lançar exceção quando o cliente não existe")
        void shouldThrowWhenClientNotFound() {
            when(clientRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> serviceOrderService.create(request(99L, 1L, null), user))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("deve recusar desconto maior que o subtotal")
        void shouldRejectDiscountAboveSubtotal() {
            stubClientAndVehicle(client, vehicle);
            stubSave();

            assertThatThrownBy(() -> serviceOrderService.create(
                    request(1L, 1L, new BigDecimal("80.01"), serviceItem()), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Desconto");
        }

        @Test
        @DisplayName("deve recusar peça com produto inativo")
        void shouldRejectInactiveProduct() {
            product.setActive(false);
            stubClientAndVehicle(client, vehicle);
            lenient().when(serviceOrderRepository.save(any(ServiceOrder.class))).thenAnswer(i -> i.getArgument(0));
            lenient().when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));

            assertThatThrownBy(() -> serviceOrderService.create(request(1L, 1L, null, partItem(1L, 1)), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("inativo");

            verifyNoInteractions(stockMovementRepository);
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("deve atualizar os dados e recalcular o total")
        void shouldUpdateOrderAndRecalculateTotal() {
            order.getItems().add(item(1L, ServiceOrderItemType.SERVICE, null, 1, "80.00"));
            stubOrderForUpdate();
            stubClientAndVehicle(client, vehicle);
            stubSave();

            ServiceOrderResponse result = serviceOrderService.update(1L,
                    request(1L, 1L, new BigDecimal("30.00")).toBuilder()
                            .entryMileage(1500)
                            .notes("Revisão")
                            .build());

            assertThat(result.entryMileage()).isEqualTo(1500);
            assertThat(result.notes()).isEqualTo("Revisão");
            assertThat(result.totalAmount()).isEqualByComparingTo("50.00");
        }

        @ParameterizedTest
        @EnumSource(value = ServiceOrderStatus.class, names = { "WAITING_PARTS", "COMPLETED", "CANCELLED" })
        @DisplayName("não deve editar OS fora de aberta ou em andamento")
        void shouldRejectUpdateWhenNotEditable(ServiceOrderStatus status) {
            order.setStatus(status);
            stubOrderForUpdate();

            assertThatThrownBy(() -> serviceOrderService.update(1L, request(1L, 1L, null)))
                    .isInstanceOf(BusinessException.class);

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve recusar veículo de outro cliente")
        void shouldRejectVehicleFromAnotherClient() {
            stubOrderForUpdate();
            stubClientAndVehicle(client, vehicle(2L, client(2L, true), true));

            assertThatThrownBy(() -> serviceOrderService.update(1L, request(1L, 2L, null)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("não pertence");

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("não deve passar a OS para um cliente inativo")
        void shouldRejectChangingToInactiveClient() {
            Client inactive = client(2L, false);
            Vehicle otherVehicle = vehicle(2L, inactive, true);
            stubOrderForUpdate();
            lenient().when(clientRepository.findById(2L)).thenReturn(Optional.of(inactive));
            lenient().when(vehicleRepository.findById(2L)).thenReturn(Optional.of(otherVehicle));

            assertThatThrownBy(() -> serviceOrderService.update(1L, request(2L, 2L, null)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("inativo");

            verify(serviceOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("não deve passar a OS para um veículo inativo")
        void shouldRejectChangingToInactiveVehicle() {
            Vehicle inactive = vehicle(2L, client, false);
            stubOrderForUpdate();
            lenient().when(clientRepository.findById(1L)).thenReturn(Optional.of(client));
            lenient().when(vehicleRepository.findById(2L)).thenReturn(Optional.of(inactive));

            assertThatThrownBy(() -> serviceOrderService.update(1L, request(1L, 2L, null)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("inativo");

            verify(serviceOrderRepository, never()).save(any());
        }

        @ParameterizedTest
        @CsvSource({ "true, false", "false, true", "false, false" })
        @DisplayName("deve salvar OS cujo cliente ou veículo foi inativado depois")
        void shouldSaveOrderWhoseClientOrVehicleWasDeactivatedLater(boolean clientActive, boolean vehicleActive) {
            client.setActive(clientActive);
            vehicle.setActive(vehicleActive);
            stubOrderForUpdate();
            stubClientAndVehicle(client, vehicle);
            stubSave();

            ServiceOrderResponse result = serviceOrderService.update(1L,
                    request(1L, 1L, null).toBuilder().notes("Atualizada").build());

            assertThat(result.notes()).isEqualTo("Atualizada");
        }

        @Test
        @DisplayName("deve comparar os ids pelo valor, não pela referência")
        void shouldCompareIdsByValue() {
            order.setClient(client(1000L, false));
            order.setVehicle(vehicle(1000L, order.getClient(), false));
            Client foundClient = client(1000L, false);
            stubOrderForUpdate();
            stubClientAndVehicle(foundClient, vehicle(1000L, foundClient, false));
            stubSave();

            assertThatCode(() -> serviceOrderService.update(1L, request(1000L, 1000L, null)))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("deve atualizar a OS para um veículo cujo dono foi alterado")
        void shouldUpdateServiceOrderForVehicleWhoseOwnerChanged() {
            Client other = client(12L, true);

            stubClientAndVehicle(client, vehicle);
            stubOrderForUpdate();
            vehicle.setClient(other);
            stubSave();

            assertThatCode(
                    () -> serviceOrderService.update(order.getId(), request(client.getId(), vehicle.getId(), null)))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("addItem")
    class AddItem {

        @Test
        @DisplayName("deve adicionar peça, baixar o estoque e recalcular o total")
        void shouldAddPartAndDeductStock() {
            stubOrderForUpdate();
            stubSave();
            when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));
            when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(i -> i.getArgument(0));

            ServiceOrderResponse result = serviceOrderService.addItem(1L, partItem(1L, 3), user);

            assertThat(result.items()).hasSize(1);
            assertThat(result.totalAmount()).isEqualByComparingTo("135.00");
            assertStockMovement(MovementType.OUT, 3, order);
        }

        @ParameterizedTest
        @EnumSource(value = ServiceOrderStatus.class, names = { "WAITING_PARTS", "COMPLETED", "CANCELLED" })
        @DisplayName("não deve adicionar item fora de aberta ou em andamento")
        void shouldRejectItemWhenNotEditable(ServiceOrderStatus status) {
            order.setStatus(status);
            stubOrderForUpdate();

            assertThatThrownBy(() -> serviceOrderService.addItem(1L, partItem(1L, 1), user))
                    .isInstanceOf(BusinessException.class);

            verifyNoInteractions(stockMovementRepository);
        }

        @Test
        @DisplayName("deve recusar peça com produto inativo")
        void shouldRejectInactiveProduct() {
            product.setActive(false);
            stubOrderForUpdate();
            when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));

            assertThatThrownBy(() -> serviceOrderService.addItem(1L, partItem(1L, 1), user))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("inativo");

            assertThat(order.getItems()).isEmpty();
            verifyNoInteractions(stockMovementRepository);
        }
    }

    @Nested
    @DisplayName("removeItem")
    class RemoveItem {

        @ParameterizedTest
        @CsvSource({ "true", "false" })
        @DisplayName("deve remover peça e estornar o estoque, mesmo com o produto inativado depois")
        void shouldRemovePartAndRestoreStock(boolean productActive) {
            product.setActive(productActive);
            ServiceOrderItem part = item(10L, ServiceOrderItemType.PART, product, 2, "45.00");
            order.getItems().add(part);
            stubOrderForUpdate();
            stubSave();
            when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));
            when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(i -> i.getArgument(0));

            ServiceOrderResponse result = serviceOrderService.removeItem(1L, 10L, user);

            assertThat(result.items()).isEmpty();
            assertThat(result.totalAmount()).isEqualByComparingTo("0");
            assertStockMovement(MovementType.IN, 2, order);
            verify(serviceOrderItemRepository).delete(part);
        }

        @Test
        @DisplayName("deve lançar exceção quando o item não é da OS")
        void shouldThrowWhenItemNotFound() {
            stubOrderForUpdate();

            assertThatThrownBy(() -> serviceOrderService.removeItem(1L, 99L, user))
                    .isInstanceOf(ResourceNotFoundException.class);

            verifyNoInteractions(stockMovementRepository);
        }
    }

    @Nested
    @DisplayName("changeStatus")
    class ChangeStatus {

        @ParameterizedTest
        @CsvSource({
                "OPEN, IN_PROGRESS",
                "OPEN, CANCELLED",
                "IN_PROGRESS, WAITING_PARTS",
                "IN_PROGRESS, COMPLETED",
                "IN_PROGRESS, CANCELLED",
                "WAITING_PARTS, IN_PROGRESS",
                "WAITING_PARTS, CANCELLED" })
        @DisplayName("deve permitir as transições válidas")
        void shouldAllowValidTransitions(ServiceOrderStatus current, ServiceOrderStatus target) {
            order.setStatus(current);
            stubOrderForUpdate();
            stubSave();

            ServiceOrderResponse result = serviceOrderService.changeStatus(1L, target, user);

            assertThat(result.status()).isEqualTo(target);
        }

        @ParameterizedTest
        @CsvSource({
                "OPEN, COMPLETED",
                "OPEN, WAITING_PARTS",
                "WAITING_PARTS, COMPLETED",
                "IN_PROGRESS, OPEN",
                "COMPLETED, CANCELLED",
                "CANCELLED, OPEN" })
        @DisplayName("deve recusar as transições inválidas")
        void shouldRejectInvalidTransitions(ServiceOrderStatus current, ServiceOrderStatus target) {
            order.setStatus(current);
            stubOrderForUpdate();

            assertThatThrownBy(() -> serviceOrderService.changeStatus(1L, target, user))
                    .isInstanceOf(BusinessException.class);

            verify(serviceOrderRepository, never()).save(any());
        }

        @ParameterizedTest
        @CsvSource({ ", 1500, 1500", "1000, 1500, 1500", "2000, 1500, 2000" })
        @DisplayName("ao concluir, deve registrar a data e nunca diminuir a quilometragem do veículo")
        void shouldSetCompletionDateAndUpdateMileage(Integer current, Integer entry, Integer expected) {
            vehicle.setCurrentMileage(current);
            order.setEntryMileage(entry);
            order.setStatus(ServiceOrderStatus.IN_PROGRESS);
            stubOrderForUpdate();
            stubSave();

            ServiceOrderResponse result = serviceOrderService.changeStatus(1L, ServiceOrderStatus.COMPLETED, user);

            assertThat(result.completedAt()).isNotNull();
            assertThat(vehicle.getCurrentMileage()).isEqualTo(expected);
        }

        @ParameterizedTest
        @CsvSource({ "true", "false" })
        @DisplayName("ao cancelar, deve estornar as peças, mesmo com o produto inativado depois")
        void shouldRestoreStockOnCancel(boolean productActive) {
            product.setActive(productActive);
            order.getItems().add(item(10L, ServiceOrderItemType.PART, product, 2, "45.00"));
            order.getItems().add(item(11L, ServiceOrderItemType.SERVICE, null, 1, "80.00"));
            stubOrderForUpdate();
            stubSave();
            when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(product));
            when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(i -> i.getArgument(0));

            serviceOrderService.changeStatus(1L, ServiceOrderStatus.CANCELLED, user);

            assertStockMovement(MovementType.IN, 2, order);
        }
    }

    private Client client(Long id, boolean active) {
        Client result = Client.builder().name("Cliente " + id).active(active).build();
        result.setId(id);
        return result;
    }

    private Vehicle vehicle(Long id, Client owner, boolean active) {
        Vehicle result = Vehicle.builder()
                .client(owner)
                .licensePlate("ABC1D2" + id)
                .brand("Honda")
                .model("CG 160")
                .active(active)
                .build();
        result.setId(id);
        return result;
    }

    private ServiceOrderItem item(Long id, ServiceOrderItemType type, Product itemProduct, int quantity,
            String unitPrice) {
        ServiceOrderItem result = ServiceOrderItem.builder()
                .serviceOrder(order)
                .type(type)
                .product(itemProduct)
                .description("Item " + id)
                .quantity(quantity)
                .unitPrice(new BigDecimal(unitPrice))
                .totalPrice(new BigDecimal(unitPrice).multiply(BigDecimal.valueOf(quantity)))
                .build();
        result.setId(id);
        return result;
    }

    private ServiceOrderRequest request(Long clientId, Long vehicleId, BigDecimal discount,
            ServiceOrderItemRequest... items) {
        return ServiceOrderRequest.builder()
                .clientId(clientId)
                .vehicleId(vehicleId)
                .discountAmount(discount)
                .items(new ArrayList<>(List.of(items)))
                .build();
    }

    private ServiceOrderItemRequest partItem(Long productId, int quantity) {
        return ServiceOrderItemRequest.builder()
                .type(ServiceOrderItemType.PART)
                .productId(productId)
                .description("Óleo Motor 10W40")
                .quantity(quantity)
                .unitPrice(new BigDecimal("45.00"))
                .build();
    }

    private ServiceOrderItemRequest serviceItem() {
        return ServiceOrderItemRequest.builder()
                .type(ServiceOrderItemType.SERVICE)
                .description("Troca de óleo")
                .quantity(1)
                .unitPrice(new BigDecimal("80.00"))
                .build();
    }

    private void stubClientAndVehicle(Client foundClient, Vehicle foundVehicle) {
        when(clientRepository.findById(foundClient.getId())).thenReturn(Optional.of(foundClient));
        when(vehicleRepository.findById(foundVehicle.getId())).thenReturn(Optional.of(foundVehicle));
    }

    private void stubOrderForUpdate() {
        when(serviceOrderRepository.findByIdWithLock(1L)).thenReturn(Optional.of(order));
    }

    private void stubSave() {
        when(serviceOrderRepository.save(any(ServiceOrder.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void assertStockMovement(MovementType type, int quantity, ServiceOrder expectedOrder) {
        ArgumentCaptor<StockMovement> movement = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getType()).isEqualTo(type);
        assertThat(movement.getValue().getQuantity()).isEqualTo(quantity);
        assertThat(movement.getValue().getServiceOrder()).isSameAs(expectedOrder);
    }
}
