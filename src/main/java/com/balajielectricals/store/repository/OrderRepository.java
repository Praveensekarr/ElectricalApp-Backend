package com.balajielectricals.store.repository;

import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    Optional<Order> findByClientRequestId(String clientRequestId);

    boolean existsByOrderRef(String orderRef);

    boolean existsByUpiReferenceAndIdNot(String upiReference, Long id);

    long countByBuyerPhoneAndStatusAndPaymentStatus(String buyerPhone, OrderStatus status, PaymentStatus paymentStatus);

    @Query("select o from Order o where o.status = com.balajielectricals.store.domain.OrderStatus.PLACED "
            + "and o.paymentStatus = com.balajielectricals.store.domain.PaymentStatus.PENDING "
            + "and o.paymentReportedAt is null "
            + "and ((o.paymentMethod = com.balajielectricals.store.domain.PaymentMethod.UPI and o.createdAt < :upiCutoff) "
            + "or (o.paymentMethod = com.balajielectricals.store.domain.PaymentMethod.CASH_AT_STORE and o.createdAt < :cashCutoff))")
    List<Order> findExpiredUnpaidOrders(@Param("upiCutoff") Instant upiCutoff, @Param("cashCutoff") Instant cashCutoff);
}
