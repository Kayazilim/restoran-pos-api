package com.restoran.pos.service.impl;

import org.springframework.security.access.prepost.PreAuthorize;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.dto.product.MenuItemResponse;
import com.restoran.pos.dto.product.ProductCreateRequest;
import com.restoran.pos.dto.product.ProductPatchRequest;
import com.restoran.pos.dto.product.ProductResponse;
import com.restoran.pos.dto.product.ProductUpdateRequest;
import com.restoran.pos.dto.allergen.AllergenResponse;
import com.restoran.pos.entity.Allergen;
import com.restoran.pos.entity.Product;
import com.restoran.pos.exception.ApiFieldError;
import com.restoran.pos.exception.BadRequestException;
import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.FieldValidationException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.repository.AllergenRepository;
import com.restoran.pos.repository.ProductRepository;
import com.restoran.pos.service.ProductService;
import com.restoran.pos.util.AllergenNames;
import com.restoran.pos.validation.DiscountValidator;
import com.restoran.pos.validation.ValidDiscount;
import com.restoran.pos.util.PatchGuard;
import com.restoran.pos.util.Texts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;

    private final AllergenRepository allergenRepository;

    public ProductServiceImpl(ProductRepository productRepository, AllergenRepository allergenRepository) {
        this.productRepository = productRepository;
        this.allergenRepository = allergenRepository;
    }

    private static final int MAX_ALLERGENS = 10;

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> findAll(String category, Boolean active) {
        return productRepository.findByFilter(category, active).stream().map(ProductResponse::from).toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public ProductResponse findById(Long id) {
        return ProductResponse.from(getProduct(id));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public ProductResponse create(ProductCreateRequest request) {
        String name = request.name().trim();
        ensureNameIsUnique(name, null);
        // Her zaman yeni bir varlık oluşturulur (persist); istemcinin gönderebileceği bir id hiçbir kaydı güncelleyemez.
        List<Allergen> allergens = resolveAllergens(request.allergens());
        Product product = new Product(name, Texts.trimToNull(request.description()), request.category().trim(),
                request.price(), request.stockQuantity(), request.active() == null || request.active());
        product.setDiscountedPrice(request.discountedPrice());
        product.replaceAllergens(allergens);
        return ProductResponse.from(productRepository.save(product));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public ProductResponse update(Long id, ProductUpdateRequest request) {
        Product product = getProduct(id);
        String name = request.name().trim();
        ensureNameIsUnique(name, id);
        List<Allergen> allergens = resolveAllergens(request.allergens());
        product.setName(name);
        product.setDescription(Texts.trimToNull(request.description()));
        product.setCategory(request.category().trim());
        product.setPrice(request.price());
        product.setDiscountedPrice(request.discountedPrice());
        product.setStockQuantity(request.stockQuantity());
        product.replaceAllergens(allergens);
        product.setActive(request.active());
        return ProductResponse.from(productRepository.update(product));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public ProductResponse patch(Long id, ProductPatchRequest request) {
        PatchGuard.ensureIdUnchanged(id, request.id());
        Product product = getProduct(id);
        // Birleşik kural ve alerjen adları, kayıt değiştirilmeden önce denetlenir.
        BigDecimal price = request.price() != null ? request.price() : product.getPrice();
        BigDecimal discountedPrice = request.discountedPrice() != null
                ? request.discountedPrice() : product.getDiscountedPrice();
        if (!DiscountValidator.isValidDiscount(price, discountedPrice)) {
            throw new FieldValidationException("discountedPrice", ValidDiscount.MESSAGE);
        }
        List<Allergen> allergens = request.allergens() == null ? null : resolveAllergens(request.allergens());
        if (request.name() != null) {
            String name = request.name().trim();
            ensureNameIsUnique(name, id);
            product.setName(name);
        }
        if (request.description() != null) {
            product.setDescription(Texts.trimToNull(request.description()));
        }
        if (request.category() != null) {
            product.setCategory(request.category().trim());
        }
        if (request.price() != null) {
            product.setPrice(request.price());
        }
        if (request.discountedPrice() != null) {
            product.setDiscountedPrice(request.discountedPrice());
        }
        if (request.stockQuantity() != null) {
            product.setStockQuantity(request.stockQuantity());
        }
        if (allergens != null) {
            product.replaceAllergens(allergens);
        }
        if (request.active() != null) {
            product.setActive(request.active());
        }
        return ProductResponse.from(productRepository.update(product));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_DELETE + "')")
    @Override
    @Transactional
    public void delete(Long id) {
        Product product = getProduct(id);
        if (productRepository.isReferencedByOrders(id)) {
            throw new ConflictException("Ürün geçmiş siparişlerde kullanıldığı için silinemez; "
                    + "menüden kaldırmak için 'active' alanını false yapın.");
        }
        // Yalnızca ara tablo satırları silinir; alerjenler korunur.
        product.replaceAllergens(List.of());
        productRepository.delete(product);
    }

    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> findMenu(String category) {
        return productRepository.findByFilter(category, true).stream().map(MenuItemResponse::from).toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public MenuItemResponse findMenuItem(Long id) {
        Product product = productRepository.findById(id)
                .filter(Product::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Menüde bu ürün bulunamadı: id=" + id));
        return MenuItemResponse.from(product);
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<AllergenResponse> findAllergens(Long productId) {
        return getProduct(productId).getAllergens().stream()
                .sorted(Comparator.comparing(Allergen::getId))
                .map(AllergenResponse::from)
                .toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public ProductResponse addAllergen(Long productId, Long allergenId) {
        Product product = getProduct(productId);
        Allergen allergen = getAllergen(allergenId);
        if (!product.getAllergens().contains(allergen) && product.getAllergens().size() >= MAX_ALLERGENS) {
            throw new BadRequestException("Bir üründe en fazla " + MAX_ALLERGENS + " alerjen olabilir.");
        }
        product.addAllergen(allergen);
        return ProductResponse.from(productRepository.update(product));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public void removeAllergen(Long productId, Long allergenId) {
        Product product = getProduct(productId);
        product.removeAllergen(getAllergen(allergenId));
        productRepository.update(product);
    }

    private Allergen getAllergen(Long id) {
        return allergenRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Alerjen", id));
    }

    /** İstekteki adları tanımlı alerjenlere çevirir; tanımsız her ad için alan hatası döner. */
    private List<Allergen> resolveAllergens(List<String> names) {
        if (names == null) {
            return List.of();
        }
        List<String> normalized = names.stream().map(AllergenNames::normalize).toList();
        Map<String, Allergen> defined = allergenRepository.findByNames(normalized).stream()
                .collect(Collectors.toMap(Allergen::getName, Function.identity()));
        List<ApiFieldError> errors = new ArrayList<>();
        for (int i = 0; i < normalized.size(); i++) {
            if (!defined.containsKey(normalized.get(i))) {
                errors.add(new ApiFieldError("allergens[" + i + "]", "Tanımsız alerjen: " + names.get(i).trim()));
            }
        }
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        return normalized.stream().distinct().map(defined::get).toList();
    }

    private Product getProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Ürün", id));
    }

    private void ensureNameIsUnique(String name, Long excludeId) {
        if (productRepository.existsByName(name, excludeId)) {
            throw new ConflictException("Bu isimde bir ürün zaten var: " + name);
        }
    }
}
