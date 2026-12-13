-- Migration V4: Track customer-reported UPI reference / payment confirmation timestamp

alter table orders
    add column if not exists upi_reference varchar(60),
    add column if not exists payment_reported_at timestamptz;
