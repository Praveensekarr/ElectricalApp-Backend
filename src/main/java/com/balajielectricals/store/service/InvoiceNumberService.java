package com.balajielectricals.store.service;

import com.balajielectricals.store.config.StoreProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Issues invoice numbers like {@code BE/26-27/0001}: prefix / Indian financial year (Apr-Mar) / serial.
 *
 * <p>GST rules require a consecutive serial per financial year (max 16 characters). The counter is bumped with a
 * single atomic upsert inside the order's own transaction: concurrent checkouts are serialised by the row lock, and
 * if an order fails and rolls back, its number is released instead of leaving a gap.
 */
@Service
public class InvoiceNumberService {

    private final JdbcTemplate jdbc;
    private final StoreProperties store;

    public InvoiceNumberService(JdbcTemplate jdbc, StoreProperties store) {
        this.jdbc = jdbc;
        this.store = store;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(LocalDate invoiceDate) {
        String fy = financialYear(invoiceDate);
        Integer serial = jdbc.queryForObject(
                "insert into invoice_counter (financial_year, last_number) values (?, 1) "
                        + "on conflict (financial_year) do update "
                        + "set last_number = invoice_counter.last_number + 1 "
                        + "returning last_number",
                Integer.class, fy);
        return format(store.invoicePrefix(), fy, serial == null ? 1 : serial);
    }

    /** 2026-11-01 -> "26-27"; 2027-02-10 -> "26-27"; 2027-04-01 -> "27-28". */
    static String financialYear(LocalDate date) {
        int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        return String.format("%02d-%02d", startYear % 100, (startYear + 1) % 100);
    }

    static String format(String prefix, String financialYear, int serial) {
        return prefix + "/" + financialYear + "/" + String.format("%04d", serial);
    }
}
