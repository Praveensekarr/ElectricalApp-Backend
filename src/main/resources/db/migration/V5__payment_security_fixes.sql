-- Migration V5: Payment security fixes (private order token, orderRef, nullable invoice_number until paid,
-- UTR uniqueness, payment/refund audit fields, payment_method, and REFUND_PENDING/REFUNDED statuses)

-- 1. Check for duplicate non-null upi_reference values BEFORE creating unique index
do $$
declare
    dup_refs text;
begin
    select string_agg(upi_reference || ' (count=' || cnt || ')', ', ')
    into dup_refs
    from (
        select upi_reference, count(*) as cnt
        from orders
        where upi_reference is not null
        group by upi_reference
        having count(*) > 1
    ) d;

    if dup_refs is not null then
        raise exception 'Migration aborted: duplicate upi_reference values exist on orders: %', dup_refs;
    end if;
end $$;

-- 2. Invoice number and invoice date are assigned only after payment is verified (or at CONFIRMED for CASH_AT_STORE)
alter table orders
    alter column invoice_number drop not null,
    alter column invoice_date drop not null;

-- 3. Add public_token, order_ref, payment_method, and payment/refund audit columns
alter table orders
    add column if not exists order_ref        varchar(20),
    add column if not exists public_token     varchar(32),
    add column if not exists payment_method   varchar(20) not null default 'UPI',
    add column if not exists paid_amount      numeric(12,2),
    add column if not exists paid_by          varchar(60),
    add column if not exists refund_reference varchar(60),
    add column if not exists refunded_by      varchar(60),
    add column if not exists refunded_at      timestamptz;

-- 4. Backfill existing rows (leave existing invoice_number untouched)
update orders set public_token = replace(gen_random_uuid()::text, '-', '') where public_token is null;
update orders set order_ref = 'BE-ORD-' || lpad(id::text, 6, '0') where order_ref is null;

-- 5. Enforce NOT NULL and uniqueness on order_ref and public_token
alter table orders
    alter column order_ref    set not null,
    alter column public_token set not null;

create unique index if not exists uq_orders_order_ref     on orders (order_ref);
create unique index if not exists uq_orders_public_token  on orders (public_token);
create unique index if not exists uq_orders_upi_reference on orders (upi_reference) where upi_reference is not null;
create index        if not exists idx_orders_open_unpaid  on orders (buyer_phone, status, payment_status);

-- 6. Update payment_status check constraint for REFUND_PENDING and REFUNDED; constrain payment_method
alter table orders drop constraint if exists chk_orders_payment;
alter table orders add constraint chk_orders_payment
    check (payment_status in ('PENDING', 'PAID', 'REFUND_PENDING', 'REFUNDED'));

alter table orders drop constraint if exists chk_orders_payment_method;
alter table orders add constraint chk_orders_payment_method
    check (payment_method in ('UPI', 'CASH_AT_STORE'));
