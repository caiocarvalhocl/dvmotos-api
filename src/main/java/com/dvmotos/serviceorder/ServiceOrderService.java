package com.dvmotos.serviceorder;

import com.dvmotos.client.Client;
import com.dvmotos.client.ClientRepository;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.product.MovementType;
import com.dvmotos.product.Product;
import com.dvmotos.product.ProductRepository;
import com.dvmotos.product.ProductService;
import com.dvmotos.product.StockMovementRequest;
import com.dvmotos.user.User;
import com.dvmotos.vehicle.Vehicle;
import com.dvmotos.vehicle.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class ServiceOrderService {

    private final ServiceOrderRepository serviceOrderRepository;
    private final ServiceOrderItemRepository serviceOrderItemRepository;
    private final ClientRepository clientRepository;
    private final VehicleRepository vehicleRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;

    // ======================== QUERIES ========================

    @Transactional(readOnly = true)
    public Page<ServiceOrderResponse> findAll(String search, ServiceOrderStatus status, Pageable pageable) {
        String term = Objects.requireNonNullElse(search, "").trim();
        Page<ServiceOrder> orders = serviceOrderRepository.search(term, term.replace("-", ""), status, pageable);

        return orders.map(ServiceOrderResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public ServiceOrderResponse findById(Long id) {
        ServiceOrder order = getOrderOrThrow(id);
        return ServiceOrderResponse.fromEntity(order);
    }

    @Transactional(readOnly = true)
    public Page<ServiceOrderResponse> findByVehicle(Long vehicleId, Pageable pageable) {
        return serviceOrderRepository.findByVehicleId(vehicleId, pageable)
                .map(ServiceOrderResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public Long countByStatus(ServiceOrderStatus status) {
        return serviceOrderRepository.countByStatus(status);
    }

    // ======================== COMMANDS ========================

    @Transactional
    public ServiceOrderResponse create(ServiceOrderRequest request, User authenticatedUser) {
        Client client = getClientForCreation(request.clientId());
        Vehicle vehicle = getVehicleForCreation(request.vehicleId());
        assertVehicleBelongsToClient(vehicle, client);

        ServiceOrder order = ServiceOrder.builder()
                .client(client)
                .vehicle(vehicle)
                .user(authenticatedUser)
                .status(ServiceOrderStatus.OPEN)
                .entryMileage(request.entryMileage())
                .discountAmount(request.discountAmount() != null ? request.discountAmount() : BigDecimal.ZERO)
                .notes(request.notes())
                .build();

        order = serviceOrderRepository.save(order);

        // Adiciona itens se vieram na criação
        if (request.items() != null && !request.items().isEmpty()) {
            lockProducts(request.items().stream()
                    .filter(item -> item.type() == ServiceOrderItemType.PART)
                    .map(ServiceOrderItemRequest::productId));
            for (ServiceOrderItemRequest itemReq : request.items()) {
                addItemToOrder(order, itemReq, authenticatedUser);
            }
            recalculateTotals(order);
            order = serviceOrderRepository.save(order);
        }

        return ServiceOrderResponse.fromEntity(order);
    }

    @Transactional
    public ServiceOrderResponse update(Long id, ServiceOrderRequest request) {
        ServiceOrder order = getOrderForUpdate(id);
        assertEditable(order);

        Client client = getClientForUpdate(request.clientId(), order);
        Vehicle vehicle = getVehicleForUpdate(request.vehicleId(), order);

        if (!request.clientId().equals(order.getClient().getId())
                || !request.vehicleId().equals(order.getVehicle().getId())) {
            assertVehicleBelongsToClient(vehicle, client);
        }

        order.setClient(client);
        order.setVehicle(vehicle);
        order.setEntryMileage(request.entryMileage());
        order.setNotes(request.notes());
        order.setDiscountAmount(request.discountAmount() != null ? request.discountAmount() : BigDecimal.ZERO);

        recalculateTotals(order);

        return ServiceOrderResponse.fromEntity(serviceOrderRepository.save(order));
    }

    @Transactional
    public ServiceOrderResponse addItem(Long osId, ServiceOrderItemRequest itemRequest, User currentUser) {
        ServiceOrder order = getOrderForUpdate(osId);
        assertEditable(order);

        addItemToOrder(order, itemRequest, currentUser);
        recalculateTotals(order);

        return ServiceOrderResponse.fromEntity(serviceOrderRepository.save(order));
    }

    @Transactional
    public ServiceOrderResponse removeItem(Long osId, Long itemId, User currentUser) {
        ServiceOrder order = getOrderForUpdate(osId);
        assertEditable(order);

        ServiceOrderItem item = order.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Item da ordem de serviço", itemId));

        restoreItemStock(order, item, "Estorno - Item removido da OS #" + osId, currentUser);

        order.getItems().remove(item);
        serviceOrderItemRepository.delete(item);
        serviceOrderItemRepository.flush();
        recalculateTotals(order);

        return ServiceOrderResponse.fromEntity(serviceOrderRepository.save(order));
    }

    @Transactional
    public ServiceOrderResponse changeStatus(Long id, ServiceOrderStatus newStatus, User currentUser) {
        ServiceOrder order = getOrderForUpdate(id);
        validateStatusTransition(order.getStatus(), newStatus);

        // Ao completar
        if (newStatus == ServiceOrderStatus.COMPLETED) {
            order.setCompletedAt(LocalDateTime.now());

            // Atualiza quilometragem do veículo se informada
            if (order.getEntryMileage() != null) {
                Vehicle vehicle = order.getVehicle();
                if (vehicle.getCurrentMileage() == null || order.getEntryMileage() > vehicle.getCurrentMileage()) {
                    vehicle.setCurrentMileage(order.getEntryMileage());
                    vehicleRepository.save(vehicle);
                }
            }
        }

        // Ao cancelar, estorna estoque de todas as peças
        if (newStatus == ServiceOrderStatus.CANCELLED) {
            lockProducts(order.getItems().stream()
                    .filter(item -> item.getType() == ServiceOrderItemType.PART)
                    .map(ServiceOrderItem::getProduct)
                    .filter(Objects::nonNull)
                    .map(Product::getId));
            for (ServiceOrderItem item : order.getItems()) {
                restoreItemStock(order, item, "Estorno - OS #" + id + " cancelada", currentUser);
            }
        }

        order.setStatus(newStatus);
        return ServiceOrderResponse.fromEntity(serviceOrderRepository.save(order));
    }

    // ======================== PRIVATE HELPERS ========================

    private Client getClientForCreation(Long clientId) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente", clientId));

        if (!client.getActive()) throw new BusinessException("Não é possível abrir uma OS para um cliente inativo");

        return client;
    }

    private Vehicle getVehicleForCreation(Long vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Veículo", vehicleId));

        if (!vehicle.getActive()) throw new BusinessException("Não é possível abrir uma OS para um veículo inativo");

        return vehicle;
    }

    private Client getClientForUpdate(Long clientId, ServiceOrder order) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente", clientId));

        if (!order.getClient().getId().equals(client.getId()) && !client.getActive()) {
            throw new BusinessException("Cliente inativo");
        }

        return client;
    }

    private Vehicle getVehicleForUpdate(Long vehicleId, ServiceOrder order) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Veículo", vehicleId));

        if (!order.getVehicle().getId().equals(vehicle.getId()) && !vehicle.getActive()) {
            throw new BusinessException("Veículo inativo");
        }

        return vehicle;
    }

    private void assertVehicleBelongsToClient(Vehicle vehicle, Client client) {
        if (!vehicle.getClient().getId().equals(client.getId())) {
            throw new BusinessException("O veículo não pertence ao cliente selecionado");
        }
    }

    private ServiceOrder getOrderOrThrow(Long id) {
        return serviceOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ordem de serviço não encontrada com id: " + id));
    }

    private ServiceOrder getOrderForUpdate(Long id) {
        return serviceOrderRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ordem de serviço não encontrada com id: " + id));
    }

    private void assertEditable(ServiceOrder order) {
        if (order.getStatus() != ServiceOrderStatus.OPEN && order.getStatus() != ServiceOrderStatus.IN_PROGRESS) {
            throw new BusinessException("Só é possível editar OS com status ABERTA ou EM ANDAMENTO");
        }
    }

    private void lockProducts(Stream<Long> productIds) {
        productIds.filter(Objects::nonNull).distinct().sorted().forEachOrdered(this::getProductForUpdate);
    }

    private Product getProductForUpdate(Long id) {
        return productRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
    }

    private void addItemToOrder(ServiceOrder order, ServiceOrderItemRequest req, User currentUser) {
        ServiceOrderItem item = ServiceOrderItem.builder()
                .serviceOrder(order)
                .type(req.type())
                .description(req.description())
                .quantity(req.quantity())
                .unitPrice(req.unitPrice())
                .totalPrice(req.unitPrice().multiply(BigDecimal.valueOf(req.quantity())))
                .build();

        // Se for peça, vincula produto e baixa estoque
        if (req.type() == ServiceOrderItemType.PART && req.productId() != null) {
            Product product = getProductForUpdate(req.productId());

            if (!product.getActive()) throw new BusinessException("Produto inativo");

            item.setProduct(product);

            doStockMovement(order, product, req.quantity(), MovementType.OUT,
                    "Saída automática - OS #" + order.getId(), currentUser);
        }

        order.getItems().add(item);
    }

    private void restoreItemStock(ServiceOrder order, ServiceOrderItem item, String reason, User currentUser) {
        if (item.getType() == ServiceOrderItemType.PART && item.getProduct() != null) {
            doStockMovement(order, item.getProduct(), item.getQuantity(), MovementType.IN, reason, currentUser);
        }
    }

    private void doStockMovement(ServiceOrder order, Product product, int quantity, MovementType type, String reason,
            User currentUser) {
        StockMovementRequest movementReq = new StockMovementRequest(type, quantity, reason);
        productService.addStockMovement(product.getId(), movementReq, currentUser, order);
    }

    private void recalculateTotals(ServiceOrder order) {
        BigDecimal services = BigDecimal.ZERO;
        BigDecimal parts = BigDecimal.ZERO;

        for (ServiceOrderItem item : order.getItems()) {
            if (item.getType() == ServiceOrderItemType.SERVICE) {
                services = services.add(item.getTotalPrice());
            } else {
                parts = parts.add(item.getTotalPrice());
            }
        }

        order.setServicesAmount(services);
        order.setPartsAmount(parts);

        BigDecimal subtotal = services.add(parts);
        BigDecimal discount = order.getDiscountAmount() != null ? order.getDiscountAmount() : BigDecimal.ZERO;

        if (discount.compareTo(subtotal) > 0) {
            throw new BusinessException(
                    "Desconto (R$ " + discount + ") não pode ser maior que o subtotal da OS (R$ " + subtotal + ")");
        }

        order.setTotalAmount(subtotal.subtract(discount));
    }

    // Mapa de transições válidas: status atual → quais status pode ir
    private static final Map<ServiceOrderStatus, Set<ServiceOrderStatus>> VALID_TRANSITIONS = Map.of(
            ServiceOrderStatus.OPEN, Set.of(
                    ServiceOrderStatus.IN_PROGRESS,
                    ServiceOrderStatus.CANCELLED),
            ServiceOrderStatus.IN_PROGRESS, Set.of(
                    ServiceOrderStatus.WAITING_PARTS,
                    ServiceOrderStatus.COMPLETED,
                    ServiceOrderStatus.CANCELLED),
            ServiceOrderStatus.WAITING_PARTS, Set.of(
                    ServiceOrderStatus.IN_PROGRESS,
                    ServiceOrderStatus.CANCELLED));

    private void validateStatusTransition(ServiceOrderStatus current, ServiceOrderStatus target) {
        if (current == ServiceOrderStatus.COMPLETED) {
            throw new BusinessException("OS já concluída não pode ter o status alterado");
        }
        if (current == ServiceOrderStatus.CANCELLED) {
            throw new BusinessException("OS cancelada não pode ter o status alterado");
        }

        Set<ServiceOrderStatus> allowed = VALID_TRANSITIONS.get(current);
        if (allowed == null || !allowed.contains(target)) {
            throw new BusinessException(
                    String.format("Transição inválida: %s → %s", current, target));
        }
    }
}
