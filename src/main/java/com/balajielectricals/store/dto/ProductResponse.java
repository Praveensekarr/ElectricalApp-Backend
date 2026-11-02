package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.Product;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ProductResponse(
        String id, String name, String brand, String category,
        BigDecimal price, BigDecimal mrp, BigDecimal bulkPrice, int bulkMinQty,
        int stock, boolean inStock, int discountPercent,
        BigDecimal rating, int reviews, String badge,
        String isiCode, String voltageGrade, String warranty,
        String specs, String description, String application, String image,
        boolean active) {

    public static ProductResponse from(Product p) {
        int discount = p.getMrp().signum() > 0
                ? p.getMrp().subtract(p.getPrice()).multiply(BigDecimal.valueOf(100))
                        .divide(p.getMrp(), 0, RoundingMode.HALF_UP).intValue()
                : 0;
        return new ProductResponse(
                p.getId(), p.getName(), p.getBrand(), p.getCategory(),
                p.getPrice(), p.getMrp(), p.getBulkPrice(), p.getBulkMinQty(),
                p.getStock(), p.getStock() > 0, discount,
                p.getRating(), p.getReviews(), p.getBadge(),
                p.getIsiCode(), p.getVoltageGrade(), p.getWarranty(),
                p.getSpecs(), p.getDescription(), p.getApplication(), p.getImage(),
                p.isActive());
    }
}
