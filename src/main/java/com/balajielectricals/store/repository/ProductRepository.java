package com.balajielectricals.store.repository;

import com.balajielectricals.store.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ProductRepository extends JpaRepository<Product, String>, JpaSpecificationExecutor<Product> {

    @Query("select distinct p.category from Product p where p.active = true order by p.category")
    List<String> findActiveCategories();

    @Query("select distinct p.brand from Product p where p.active = true order by p.brand")
    List<String> findActiveBrands();

    /** Next number for a new SKU (BE-112, BE-113, ...). Race-free: backed by a Postgres sequence. */
    @Query(value = "select nextval('product_sku_seq')", nativeQuery = true)
    Long nextSkuNumber();

    // ---- Atomic stock updates. Done in SQL (not read-modify-write) so concurrent orders and admin edits
    // ---- can never lose an update or push stock below zero.

    /** Deducts stock. Returns 0 when the product is inactive/missing or has fewer than {@code qty} units. */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock - :qty, p.updatedAt = :now "
            + "where p.id = :id and p.active = true and p.stock >= :qty")
    int decrementStock(@Param("id") String id, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock + :qty, p.updatedAt = :now where p.id = :id")
    int incrementStock(@Param("id") String id, @Param("qty") int qty, @Param("now") Instant now);

    /** Adds {@code delta} (may be negative). Returns 0 when the product is missing or stock would go below zero. */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock + :delta, p.updatedAt = :now "
            + "where p.id = :id and p.stock + :delta >= 0")
    int adjustStock(@Param("id") String id, @Param("delta") int delta, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = :stock, p.updatedAt = :now where p.id = :id")
    int setStock(@Param("id") String id, @Param("stock") int stock, @Param("now") Instant now);
}
