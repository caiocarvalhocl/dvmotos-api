package com.dvmotos.product;

import com.dvmotos.category.Category;
import com.dvmotos.category.CategoryRepository;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.serviceorder.ServiceOrder;
import com.dvmotos.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StockMovementRepository stockMovementRepository;

    @Transactional(readOnly = true)
    public Page<ProductResponse> findAll(String search, Boolean active, Pageable pageable) {
        Page<Product> products;
        boolean hasSearch = search != null && !search.trim().isEmpty();

        if (hasSearch && active != null) {
            products = productRepository.searchWithStatus(search.trim(), active, pageable);
        } else if (hasSearch) {
            products = productRepository.searchAll(search.trim(), pageable);
        } else if (active != null) {
            products = productRepository.findByActive(active, pageable);
        } else {
            products = productRepository.findAll(pageable);
        }

        return products.map(ProductResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public ProductResponse findById(Long id) {
        return ProductResponse.fromEntity(productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id)));
    }

    @Transactional(readOnly = true)
    public ProductResponse findByBarcode(String barcode) {
        return ProductResponse.fromEntity(productRepository.findByBarcode(barcode)
                .orElseThrow(() -> new ResourceNotFoundException("Produto não encontrado com o código de barras: " + barcode)));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> findLowStock() {
        return productRepository.findLowStockProducts().stream()
                .map(ProductResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Long countLowStock() {
        return productRepository.countLowStockProducts();
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (request.barcode() != null && !request.barcode().isBlank()
                && productRepository.existsByBarcode(request.barcode())) {
            throw new BusinessException("Já existe um produto com este código de barras");
        }

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findById(request.categoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Categoria não encontrada com id: " + request.categoryId()));
        }

        Product product = Product.builder()
                .name(request.name())
                .description(request.description())
                .barcode(request.barcode())
                .category(category)
                .costPrice(request.costPrice())
                .salePrice(request.salePrice())
                .stockQuantity(request.stockQuantity())
                .minimumStock(request.minimumStock() != null ? request.minimumStock() : 0)
                .unit(request.unit() != null ? request.unit() : "UN")
                .build();

        return ProductResponse.fromEntity(productRepository.save(product));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));

        if (request.barcode() != null && !request.barcode().isBlank()
                && !productRepository.findByBarcodeAndIdNot(request.barcode(), id).isEmpty()) {
            throw new BusinessException("Já existe um produto com este código de barras");
        }

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findById(request.categoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Categoria não encontrada com id: " + request.categoryId()));
        }

        product.setName(request.name());
        product.setDescription(request.description());
        product.setBarcode(request.barcode());
        product.setCategory(category);
        product.setCostPrice(request.costPrice());
        product.setSalePrice(request.salePrice());
        product.setMinimumStock(request.minimumStock() != null ? request.minimumStock() : 0);
        product.setUnit(request.unit() != null ? request.unit() : "UN");
        // Nota: stockQuantity não é atualizado diretamente, use movimentações

        return ProductResponse.fromEntity(productRepository.save(product));
    }

    @Transactional
    public void delete(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
        product.setActive(false);
        productRepository.save(product);
    }

    @Transactional
    public ProductResponse toggleStatus(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
        product.setActive(!product.getActive());
        return ProductResponse.fromEntity(productRepository.save(product));
    }

    // ============ STOCK MOVEMENTS ============

    @Transactional
    public StockMovementResponse addStockMovement(Long productId, StockMovementRequest request, User currentUser) {
        return addStockMovement(productId, request, currentUser, null);
    }

    @Transactional
    public StockMovementResponse addStockMovement(Long productId, StockMovementRequest request, User currentUser,
            ServiceOrder serviceOrder) {
        if (request.type() != MovementType.ADJUSTMENT && request.quantity() == 0) {
            throw new BusinessException("Quantidade deve ser maior que zero");
        }

        Product product = productRepository.findByIdWithLock(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", productId));

        int previousQty = product.getStockQuantity();
        int newQty;

        switch (request.type()) {
            case IN:
                newQty = previousQty + request.quantity();
                break;
            case OUT:
                if (previousQty < request.quantity()) {
                    throw new BusinessException("Estoque insuficiente. Disponível: " + previousQty);
                }
                newQty = previousQty - request.quantity();
                break;
            case ADJUSTMENT:
                newQty = request.quantity(); // Ajuste direto para o valor informado
                break;
            default:
                throw new BusinessException("Tipo de movimentação inválido");
        }

        StockMovement movement = StockMovement.builder()
                .product(product)
                .type(request.type())
                .quantity(request.quantity())
                .previousQuantity(previousQty)
                .newQuantity(newQty)
                .reason(request.reason())
                .user(currentUser)
                .serviceOrder(serviceOrder)
                .build();

        product.setStockQuantity(newQty);
        productRepository.save(product);

        return StockMovementResponse.fromEntity(stockMovementRepository.save(movement));
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getStockMovements(Long productId, Pageable pageable) {
        return stockMovementRepository.findByProductIdOrderByCreatedAtDesc(productId, pageable)
                .map(StockMovementResponse::fromEntity);
    }
}
