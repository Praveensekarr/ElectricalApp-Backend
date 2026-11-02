package com.balajielectricals.store.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @Column(name = "id", nullable = false, length = 20)
    private String id;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "brand", nullable = false, length = 100)
    private String brand;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "mrp", nullable = false, precision = 12, scale = 2)
    private BigDecimal mrp;

    @Column(name = "bulk_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal bulkPrice;

    @Column(name = "bulk_min_qty", nullable = false)
    private int bulkMinQty = 5;

    @Column(name = "stock", nullable = false)
    private int stock;

    @Column(name = "rating", nullable = false, precision = 2, scale = 1)
    private BigDecimal rating = BigDecimal.ZERO;

    @Column(name = "reviews", nullable = false)
    private int reviews;

    @Column(name = "badge", length = 80)
    private String badge;

    @Column(name = "isi_code", length = 80)
    private String isiCode;

    @Column(name = "voltage_grade", length = 120)
    private String voltageGrade;

    @Column(name = "warranty", length = 200)
    private String warranty;

    @Column(name = "specs", length = 1000)
    private String specs;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "application", length = 1000)
    private String application;

    @Column(name = "image", length = 1000)
    private String image;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {
        // for JPA
    }

    public Product(String id) {
        this.id = id;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public BigDecimal getMrp() { return mrp; }
    public void setMrp(BigDecimal mrp) { this.mrp = mrp; }
    public BigDecimal getBulkPrice() { return bulkPrice; }
    public void setBulkPrice(BigDecimal bulkPrice) { this.bulkPrice = bulkPrice; }
    public int getBulkMinQty() { return bulkMinQty; }
    public void setBulkMinQty(int bulkMinQty) { this.bulkMinQty = bulkMinQty; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public int getReviews() { return reviews; }
    public void setReviews(int reviews) { this.reviews = reviews; }
    public String getBadge() { return badge; }
    public void setBadge(String badge) { this.badge = badge; }
    public String getIsiCode() { return isiCode; }
    public void setIsiCode(String isiCode) { this.isiCode = isiCode; }
    public String getVoltageGrade() { return voltageGrade; }
    public void setVoltageGrade(String voltageGrade) { this.voltageGrade = voltageGrade; }
    public String getWarranty() { return warranty; }
    public void setWarranty(String warranty) { this.warranty = warranty; }
    public String getSpecs() { return specs; }
    public void setSpecs(String specs) { this.specs = specs; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getApplication() { return application; }
    public void setApplication(String application) { this.application = application; }
    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
