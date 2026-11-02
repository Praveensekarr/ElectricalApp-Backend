package com.balajielectricals.store.service;

import com.balajielectricals.store.domain.Product;
import com.balajielectricals.store.dto.ProductRequest;
import com.balajielectricals.store.dto.ProductResponse;
import com.balajielectricals.store.dto.StockUpdateRequest;
import com.balajielectricals.store.exception.ApiException;
import com.balajielectricals.store.exception.BusinessRuleException;
import com.balajielectricals.store.exception.ConflictException;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.repository.ProductRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ProductService {

    /** Mirrors the storefront's catalogue filters. "All" / "All Categories" mean "no filter". */
    public record Filter(String category, String brand, String query, BigDecimal maxPrice,
                         boolean inStockOnly, String sort, boolean includeInactive) {
    }

    private static final Set<String> SORTS = Set.of("popular", "price-asc", "price-desc", "discount");
    private static final BigDecimal DEFAULT_BULK_FACTOR = new BigDecimal("0.94");
    private static final int DEFAULT_BULK_MIN_QTY = 5;

    private final ProductRepository products;
    private final Clock clock;

    public ProductService(ProductRepository products, Clock clock) {
        this.products = products;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reads

    @Transactional(readOnly = true)
    public List<ProductResponse> list(Filter filter) {
        String sort = filter.sort() == null || filter.sort().isBlank() ? "popular" : filter.sort();
        if (!SORTS.contains(sort)) {
            throw new ApiException(400, "INVALID_SORT", "sort must be one of: popular, price-asc, price-desc, discount");
        }
        List<Product> found = products.findAll(specification(filter), Sort.by("id"));
        return found.stream().sorted(comparator(sort)).map(ProductResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse get(String id, boolean includeInactive) {
        Product product = products.findById(id).orElseThrow(() -> notFound(id));
        if (!product.isActive() && !includeInactive) {
            throw notFound(id);
        }
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return products.findActiveCategories();
    }

    @Transactional(readOnly = true)
    public List<String> brands() {
        return products.findActiveBrands();
    }

    // ----------------------------------------------------------------- writes

    @Transactional
    public ProductResponse create(ProductRequest req) {
        Product product = new Product("BE-" + products.nextSkuNumber());
        apply(product, req);
        product.setStock(req.stock() == null ? 0 : req.stock());
        product.setActive(req.active() == null || req.active());
        return ProductResponse.from(products.save(product));
    }

    /** Updates catalogue details. Stock is deliberately untouched - use {@link #updateStock}. */
    @Transactional
    public ProductResponse update(String id, ProductRequest req) {
        Product product = products.findById(id).orElseThrow(() -> notFound(id));
        apply(product, req);
        if (req.active() != null) {
            product.setActive(req.active());
        }
        return ProductResponse.from(product);
    }

    /** Soft delete: the product disappears from the shop but old invoices that reference it stay intact. */
    @Transactional
    public void deactivate(String id) {
        Product product = products.findById(id).orElseThrow(() -> notFound(id));
        product.setActive(false);
    }

    @Transactional
    public ProductResponse updateStock(String id, StockUpdateRequest req) {
        if ((req.stock() == null) == (req.delta() == null)) {
            throw new BusinessRuleException("INVALID_STOCK_UPDATE", "Send exactly one of 'stock' or 'delta'");
        }
        int rows;
        if (req.stock() != null) {
            rows = products.setStock(id, req.stock(), clock.instant());
        } else {
            rows = products.adjustStock(id, req.delta(), clock.instant());
        }
        if (rows == 0) {
            if (!products.existsById(id)) {
                throw notFound(id);
            }
            throw new ConflictException("INSUFFICIENT_STOCK", "Stock cannot go below zero");
        }
        // the update ran in SQL; this product was not loaded earlier in the transaction, so this read is fresh
        return ProductResponse.from(products.findById(id).orElseThrow(() -> notFound(id)));
    }

    // ---------------------------------------------------------------- helpers

    private void apply(Product product, ProductRequest req) {
        BigDecimal price = money(req.price());
        BigDecimal mrp = money(req.mrp());
        if (mrp.compareTo(price) < 0) {
            throw new BusinessRuleException("INVALID_MRP", "MRP cannot be lower than the selling price");
        }
        BigDecimal bulkPrice = req.bulkPrice() != null
                ? money(req.bulkPrice())
                : money(price.multiply(DEFAULT_BULK_FACTOR).setScale(0, RoundingMode.HALF_UP));
        if (bulkPrice.compareTo(price) > 0) {
            throw new BusinessRuleException("INVALID_BULK_PRICE", "Bulk price cannot be higher than the selling price");
        }

        product.setName(req.name().trim());
        product.setBrand(req.brand().trim());
        product.setCategory(req.category().trim());
        product.setPrice(price);
        product.setMrp(mrp);
        product.setBulkPrice(bulkPrice);
        product.setBulkMinQty(req.bulkMinQty() == null ? DEFAULT_BULK_MIN_QTY : req.bulkMinQty());
        if (req.rating() != null) {
            product.setRating(req.rating().setScale(1, RoundingMode.HALF_UP));
        }
        if (req.reviews() != null) {
            product.setReviews(req.reviews());
        }
        product.setBadge(blankToNull(req.badge()));
        product.setIsiCode(blankToNull(req.isiCode()));
        product.setVoltageGrade(blankToNull(req.voltageGrade()));
        product.setWarranty(blankToNull(req.warranty()));
        product.setSpecs(blankToNull(req.specs()));
        product.setDescription(blankToNull(req.description()));
        product.setApplication(blankToNull(req.application()));
        product.setImage(blankToNull(req.image()));
    }

    private static Specification<Product> specification(Filter f) {
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();

        if (!f.includeInactive()) {
            spec = spec.and((root, query, cb) -> cb.isTrue(root.<Boolean>get("active")));
        }
        if (isFilter(f.category(), "All Categories")) {
            String category = f.category().trim().toLowerCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.<String>get("category")), category));
        }
        if (isFilter(f.brand(), "All")) {
            String brand = f.brand().trim().toLowerCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.<String>get("brand")), brand));
        }
        if (f.query() != null && !f.query().isBlank()) {
            String like = "%" + escapeLike(f.query().trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("name")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("brand")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("specs")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("id")), like, '\\')));
        }
        if (f.maxPrice() != null) {
            BigDecimal max = f.maxPrice();
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.<BigDecimal>get("price"), max));
        }
        if (f.inStockOnly()) {
            spec = spec.and((root, query, cb) -> cb.greaterThan(root.<Integer>get("stock"), 0));
        }
        return spec;
    }

    private static boolean isFilter(String value, String allLabel) {
        return value != null && !value.isBlank() && !value.trim().equalsIgnoreCase(allLabel);
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Comparator<Product> comparator(String sort) {
        return switch (sort) {
            case "price-asc" -> Comparator.comparing(Product::getPrice);
            case "price-desc" -> Comparator.comparing(Product::getPrice).reversed();
            case "discount" -> Comparator.comparing(ProductService::discountRatio).reversed();
            default -> Comparator.comparing(ProductService::popularity).reversed();   // "popular"
        };
    }

    private static BigDecimal popularity(Product p) {
        return p.getRating().multiply(BigDecimal.valueOf(p.getReviews()));
    }

    private static BigDecimal discountRatio(Product p) {
        return p.getMrp().subtract(p.getPrice()).divide(p.getMrp(), 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static NotFoundException notFound(String id) {
        return new NotFoundException("Product " + id + " not found");
    }
}
