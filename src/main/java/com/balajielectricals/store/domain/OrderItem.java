package com.balajielectricals.store.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** One invoice line. Name, brand and prices are copied from the product at the time of sale. */
@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "line_no", nullable = false)
    private int lineNo;

    @Column(name = "product_id", nullable = false, length = 20)
    private String productId;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(name = "brand", nullable = false, length = 100)
    private String brand;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "mrp", nullable = false, precision = 12, scale = 2)
    private BigDecimal mrp;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "bulk_applied", nullable = false)
    private boolean bulkApplied;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    protected OrderItem() {
        // for JPA
    }

    public OrderItem(int lineNo, String productId, String productName, String brand, int quantity,
                     BigDecimal mrp, BigDecimal unitPrice, boolean bulkApplied, BigDecimal lineTotal) {
        this.lineNo = lineNo;
        this.productId = productId;
        this.productName = productName;
        this.brand = brand;
        this.quantity = quantity;
        this.mrp = mrp;
        this.unitPrice = unitPrice;
        this.bulkApplied = bulkApplied;
        this.lineTotal = lineTotal;
    }

    void setOrder(Order order) { this.order = order; }

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public int getLineNo() { return lineNo; }
    public String getProductId() { return productId; }
    public String getProductName() { return productName; }
    public String getBrand() { return brand; }
    public int getQuantity() { return quantity; }
    public BigDecimal getMrp() { return mrp; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public boolean isBulkApplied() { return bulkApplied; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
