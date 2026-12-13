-- Reference / Manual Backfill SQL (Read-Only Copy of V5__payment_security_fixes.sql)
-- Run duplicate check first; do not run if duplicates are reported.

-- 1. Check for duplicate non-null upi_reference values
SELECT upi_reference, COUNT(*) AS cnt
FROM orders
WHERE upi_reference IS NOT NULL
GROUP BY upi_reference
HAVING COUNT(*) > 1;

-- 2. Make invoice_number and invoice_date nullable until payment is verified
ALTER TABLE orders
    ALTER COLUMN invoice_number DROP NOT NULL,
    ALTER COLUMN invoice_date DROP NOT NULL;

-- 3. Add new columns
ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS order_ref        VARCHAR(20),
    ADD COLUMN IF NOT EXISTS public_token     VARCHAR(32),
    ADD COLUMN IF NOT EXISTS payment_method   VARCHAR(20) NOT NULL DEFAULT 'UPI',
    ADD COLUMN IF NOT EXISTS paid_amount      NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS paid_by          VARCHAR(60),
    ADD COLUMN IF NOT EXISTS refund_reference VARCHAR(60),
    ADD COLUMN IF NOT EXISTS refunded_by      VARCHAR(60),
    ADD COLUMN IF NOT EXISTS refunded_at      TIMESTAMPTZ;

-- 4. Backfill existing rows (existing invoice numbers untouched)
UPDATE orders SET public_token = replace(gen_random_uuid()::text, '-', '') WHERE public_token IS NULL;
UPDATE orders SET order_ref = 'BE-ORD-' || lpad(id::text, 6, '0') WHERE order_ref IS NULL;

-- 5. Constraints & partial unique index
ALTER TABLE orders
    ALTER COLUMN order_ref    SET NOT NULL,
    ALTER COLUMN public_token SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_orders_order_ref     ON orders (order_ref);
CREATE UNIQUE INDEX IF NOT EXISTS uq_orders_public_token  ON orders (public_token);
CREATE UNIQUE INDEX IF NOT EXISTS uq_orders_upi_reference ON orders (upi_reference) WHERE upi_reference IS NOT NULL;
CREATE INDEX        IF NOT EXISTS idx_orders_open_unpaid  ON orders (buyer_phone, status, payment_status);

ALTER TABLE orders DROP CONSTRAINT IF EXISTS chk_orders_payment;
ALTER TABLE orders ADD CONSTRAINT chk_orders_payment
    CHECK (payment_status IN ('PENDING', 'PAID', 'REFUND_PENDING', 'REFUNDED'));

ALTER TABLE orders DROP CONSTRAINT IF EXISTS chk_orders_payment_method;
ALTER TABLE orders ADD CONSTRAINT chk_orders_payment_method
    CHECK (payment_method IN ('UPI', 'CASH_AT_STORE'));
