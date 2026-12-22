# StockFlow

[![Java CI](https://github.com/shahid3278/stockflow-spring-boot/actions/workflows/ci.yml/badge.svg)](https://github.com/shahid3278/stockflow-spring-boot/actions/workflows/ci.yml)

A local inventory and order manager built with Java 17, Spring Boot 3.5, JPA and Flyway. A browser dashboard tracks units, inventory value in INR, low-stock items and active orders. The central challenge is keeping stock accurate when two buyers request the last units at the same time.

[Quick start](#quick-start) | [Two-minute demo](#two-minute-demo) | [Allocation rules](#how-allocation-works) | [HTTP API](#http-api)

![StockFlow demo showing six sample products, three low-stock alerts and one sold-out item](docs/dashboard.png)

**Try the API** with `POST /api/orders`. Either every line is allocated or the entire order rolls back. Use `POST /api/orders/{id}/cancel` to restore the units exactly once.

## Quick start

Install JDK 17 and Maven 3.9+. From the directory containing `pom.xml` run

```sh
mvn -B verify
java -jar target/stockflow-1.0.0.jar
```

Open [StockFlow](http://127.0.0.1:8081/) and check [health](http://127.0.0.1:8081/actuator/health). The default workspace starts empty and persists in `data/stockflow.mv.db`. Always launch from the project root. Stop with Ctrl+C. On Windows, `Start-StockFlow.cmd` runs the packaged JAR and builds it if missing. Run Maven again after changing source.

This portfolio app has no login. Keep it on loopback and use synthetic data. It does not process payments or store customer information.

## Two-minute demo

Stop the default server first or add `--server.port=8082` and open that port instead.

```sh
java -jar target/stockflow-1.0.0.jar --spring.profiles.active=demo
```

Demo mode loads six synthetic stationery products in memory and resets after shutdown.

1. Check **Inventory** for 141 units across six SKUs. Three items are at or below their alert threshold, including one with no stock.
2. Choose **New order**, then **Add line**. One Arc reading lamp and one Ash desk tray total ₹3,349. Place the order. Stock falls to 139.
3. In **Orders**, open **Details** and review the captured unit prices. Cancel and confirm. The receipt remains in history and stock returns to 141.
4. Search for `ORG-012` and restock 15 units. The badge changes from **Out of stock** to **In stock**.
5. Add a product and try its SKU again with different capitalization. Both forms normalize to the same key.

## How allocation works

The [controller](src/main/java/dev/stockflow/Api.java) validates JSON records. The [service](src/main/java/dev/stockflow/Inventory.java) owns the transaction. The [repositories](src/main/java/dev/stockflow/Repositories.java) use pessimistic write locks. The [dashboard](src/main/resources/static) uses same-origin requests and needs no frontend build.

- Each cart contains 1–50 distinct product IDs. A sorted map imposes a consistent lock order, including when two carts list the same products in reverse order.
- While holding each lock, the service checks stock, deducts units and snapshots the SKU, name and price. Any missing item or shortfall rolls back the whole order. Prices and totals use BigDecimal on the server.
- Cancellation locks the sale first. A recorded cancellation timestamp makes repeated requests safe. The first cancellation restores every line in ascending product ID order.
- Order creation and restocking are **not idempotent**. Check history or inventory before retrying after a lost response. The UI disables the submit button during a request.
- Search, status filtering and dashboard totals run in the browser over full lists. For larger catalogs, add server pagination and aggregate queries. The UI preview uses browser numbers. The receipt is authoritative.

## Schema

[Flyway V1](src/main/resources/db/migration/V1__inventory.sql) creates the schema. Hibernate validates it on startup.

| Table | Purpose | Constraints |
| --- | --- | --- |
| products | SKU, name, unit price, available units, low-stock threshold | Unique SKU, positive price, nonnegative stock and threshold |
| sales | Placement and optional cancellation timestamps | Identity primary key |
| sale_lines | Quantity and product snapshot per order | Composite key (sale_id, product_id), two foreign keys, positive quantity and price |

## HTTP API

Use JSON for request bodies. Product and order creation return 201. Successful reads, restocks and cancellations return 200. Validation errors return 400, missing records 404 and stock or SKU conflicts 409 with Problem Details JSON.

| Method | Path | Operation |
| --- | --- | --- |
| GET / POST | /api/products | List or create products |
| POST | /api/products/{id}/restock | Add units |
| GET / POST | /api/orders | List newest first or allocate an order |
| GET | /api/orders/{id} | Read a receipt |
| POST | /api/orders/{id}/cancel | Restore stock once |

Example in Bash on an empty default database. Substitute returned IDs if necessary.

```sh
api=http://127.0.0.1:8081/api
curl -sS "$api/products" -H 'Content-Type: application/json' -d '{"sku":"PEN-1","name":"Pen","price":19.95,"stock":6,"threshold":2}'
curl -sS "$api/products/1/restock" -H 'Content-Type: application/json' -d '{"quantity":3}'
curl -sS "$api/orders" -H 'Content-Type: application/json' -d '{"lines":[{"productId":1,"quantity":2}]}'
curl -sS "$api/orders/1"
curl -sS -X POST "$api/orders/1/cancel"
```

## Verification

[Integration tests](src/test/java/dev/stockflow/InventoryTest.java) start a real HTTP server on a random port and a separate in-memory H2 database. They cover creation and restocking, duplicate SKU and invalid quantity rejection, multi-line totals, rollback, repeated cancellation and concurrent allocation. In the race test two HTTP clients each request four of five units. Exactly one must succeed and one unit must remain.

GitHub Actions runs `mvn -B -ntp verify` on Java 17 for pushes and pull requests.

## Optional environments

**PostgreSQL.** Provide an empty database with schema creation privileges. Set `DB_URL` (for example `jdbc:postgresql://localhost:5432/stockflow`), `DB_USER` and `DB_PASSWORD` in the environment, then run `java -jar target/stockflow-1.0.0.jar --spring.profiles.active=postgres`. Use one profile at a time. Keep credentials outside Git.

**Docker.** With port 8081 free, use a named volume to retain the H2 file.

```sh
docker build -t stockflow .
docker run --rm -p 127.0.0.1:8081:8081 -v stockflow-data:/app/data stockflow
```

The integration suite exercises H2. Docker and PostgreSQL require separate environment checks.
