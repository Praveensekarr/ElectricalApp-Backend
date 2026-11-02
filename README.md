# Balaji Electricals - Backend API

Spring Boot 4.1 / Java 21 / PostgreSQL / Flyway / stateless JWT (HS256).

> **Build status:** written without access to Maven Central, so `mvn` has not been run on this code yet.
> The pricing, GST, store-hours and validation logic is unit-tested; the SQL migrations were executed on
> PostgreSQL 16 and every entity column was checked against the schema. First thing to do on your machine:
> `mvn clean verify`.

## Run it

```bash
docker compose up -d                 # PostgreSQL (needs DB_PASSWORD exported)
export DB_PASSWORD=... JWT_SECRET=$(openssl rand -base64 48) ADMIN_USERNAME=manager ADMIN_PASSWORD='a-long-password'
mvn spring-boot:run                  # Flyway creates the schema and seeds the 11 starter products
```

## Endpoints

| Method | Path | Access | Purpose |
|---|---|---|---|
| GET | `/api/store/status` | public | `{ "isOpen": true, ... }` evaluated in IST on the server |
| GET | `/api/products` | public | filters: `category, brand, q, maxPrice, inStockOnly, sort` (`popular\|price-asc\|price-desc\|discount`) |
| GET | `/api/products/{id}` `/categories` `/brands` | public | |
| POST | `/api/orders/quote` | public | server-priced cart: bulk tiers, coupon, CGST/SGST |
| POST | `/api/orders` | public | saves the checkout, issues the invoice (`BE/26-27/0001`) |
| POST | `/api/auth/login` | public | `{username,password}` -> `{accessToken,...}` |
| GET | `/api/auth/me` | any valid token | |
| GET/POST | `/api/admin/products` | ADMIN | list all (incl. inactive) / create |
| PUT / DELETE | `/api/admin/products/{id}` | ADMIN | edit details (not stock) / soft-delete |
| PATCH | `/api/admin/products/{id}/stock` | ADMIN | `{"delta":-3}` or `{"stock":40}` (atomic, never below 0) |
| GET | `/api/admin/orders` | ADMIN | `status, paymentStatus, page, size` |
| GET / PATCH | `/api/admin/orders/{id}` | ADMIN | invoice record / `{status, paymentStatus}` |

Send the token as `Authorization: Bearer <token>`. Errors always look like
`{timestamp,status,error,code,message,path,violations?}`.

Order request:
```json
{ "customer": {"name":"Ravi","phone":"94421 90934","address":"...","gstin":""},
  "items": [{"productId":"BE-101","qty":5}], "couponCode":"BALAJI5",
  "fulfillment":"Same-Day Site Delivery (Kalangani / Namakkal)", "clientRequestId":"<uuid>" }
```

## Design decisions you should know about

- **The server sets every price.** The browser sends only product IDs and quantities. The frontend's
  "contractor bulk pricing" toggle (bulk price at any quantity) is *not* honoured: bulk applies only when
  `qty >= bulkMinQty`. Show the numbers returned by `/api/orders/quote`.
- **GST** is carved out of the GST-inclusive price to paise precision (the frontend rounded to whole rupees,
  so invoices can differ by up to Rs 0.50). A buyer GSTIN from another state switches the split to IGST.
  GSTINs are checksum-validated.
- **Stock is deducted when the admin sets an order to CONFIRMED**, not when an anonymous visitor submits it,
  so junk orders cannot drain inventory. Cancelling a confirmed order returns the stock.
- **Invoice numbers** are consecutive per Indian financial year and roll back with a failed order (no gaps).
- Admin product edits never touch stock; stock only changes through atomic SQL updates.
- New products start at rating 0 / 0 reviews (the frontend defaulted to an invented 4.9 / 12).
- Login and order endpoints are rate-limited per IP (in memory, per instance).

## Wiring the React app

1. Replace `INITIAL_PRODUCTS`/localStorage with `GET /api/products`.
2. Replace `checkStoreOpenIST` + the time-API fetches with `GET /api/store/status`.
3. Cart totals -> `POST /api/orders/quote`; "GST Bill" -> `POST /api/orders` with a fresh `clientRequestId`.
4. Admin mode -> login screen calling `/api/auth/login`; use `/api/admin/*` for stock and product changes.

## Known gaps

- Invoice lines carry no HSN codes and tax is computed on the total (as the frontend does). Add `hsn_code`
  to products if your accountant needs line-level GST.
- No integration tests (they need Testcontainers/Docker); unit tests cover the pure logic.
- Electrician-booking requests are not persisted yet.
