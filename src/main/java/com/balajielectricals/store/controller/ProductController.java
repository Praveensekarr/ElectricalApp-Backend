package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.ProductResponse;
import com.balajielectricals.store.service.ProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/** Public, read-only catalogue. */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * {@code GET /api/products?category=Switchgear%20%26%20MCBs&brand=Legrand&q=mcb&maxPrice=500&inStockOnly=true&sort=price-asc}
     * All parameters are optional. sort: popular (default) | price-asc | price-desc | discount.
     */
    @GetMapping
    public List<ProductResponse> list(@RequestParam(required = false) String category,
                                      @RequestParam(required = false) String brand,
                                      @RequestParam(name = "q", required = false) String query,
                                      @RequestParam(required = false) BigDecimal maxPrice,
                                      @RequestParam(defaultValue = "false") boolean inStockOnly,
                                      @RequestParam(defaultValue = "popular") String sort) {
        return productService.list(new ProductService.Filter(category, brand, query, maxPrice, inStockOnly, sort, false));
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return productService.categories();
    }

    @GetMapping("/brands")
    public List<String> brands() {
        return productService.brands();
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable String id) {
        return productService.get(id, false);
    }
}
