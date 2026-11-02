package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.ProductRequest;
import com.balajielectricals.store.dto.ProductResponse;
import com.balajielectricals.store.dto.StockUpdateRequest;
import com.balajielectricals.store.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Store-manager inventory console. Everything under /api/admin requires ROLE_ADMIN (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    private final ProductService productService;

    public AdminProductController(ProductService productService) {
        this.productService = productService;
    }

    /** Full catalogue including products that have been switched off. */
    @GetMapping
    public List<ProductResponse> listAll(@RequestParam(required = false) String category,
                                         @RequestParam(required = false) String brand,
                                         @RequestParam(name = "q", required = false) String query) {
        return productService.list(new ProductService.Filter(category, brand, query, null, false, "popular", true));
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable String id) {
        return productService.get(id, true);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return productService.create(request);
    }

    /** Edits catalogue details. Does not touch stock. */
    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable String id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    /** Body: {@code {"delta": -3}} to adjust, or {@code {"stock": 40}} to set an absolute count. */
    @PatchMapping("/{id}/stock")
    public ProductResponse updateStock(@PathVariable String id, @Valid @RequestBody StockUpdateRequest request) {
        return productService.updateStock(id, request);
    }

    /** Soft delete: hides the product from the shop; old invoices keep working. Re-enable with PUT {"active": true}. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable String id) {
        productService.deactivate(id);
    }
}
