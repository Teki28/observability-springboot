# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run

```bash
# Resolve / download dependencies
mvn dependency:resolve

# Compile all modules
mvn compile

# Package all fat JARs (required before docker-compose up)
mvn package -DskipTests

# Run a single service locally
mvn spring-boot:run -pl bank-service
mvn spring-boot:run -pl stock-service
mvn spring-boot:run -pl store-service   # start bank + stock first

# Run tests
mvn test                        # all modules
mvn test -pl bank-service       # single module
mvn test -pl bank-service -Dtest=BankServiceTest  # single test class
```

Start order matters: **bank-service** and **stock-service** must be up before **store-service** (store calls them synchronously on each request).

## Infra (Docker Compose)

```bash
# Start the full observability stack only (run apps locally via Maven)
docker-compose up otel-collector tempo loki prometheus grafana

# Start everything including app containers (requires mvn package first)
docker-compose up
```

| UI | URL |
|---|---|
| Swagger UI | `http://localhost:808x/swagger-ui.html` (8080/8081/8082) |
| Grafana | `http://localhost:3000` (anonymous admin, no login) |
| Prometheus | `http://localhost:9090` |
| Tempo | `http://localhost:3200` |
| Loki | `http://localhost:3100` |

## Architecture

Single Maven multi-module project (Java 25). Three Spring Boot services share a common parent `pom.xml` that declares all dependencies.

```
store-service  :8080   ← orchestrates buy/sell
    → bank-service  :8081   (in-memory account balances, cents)
    → stock-service :8082   (in-memory item inventory)
```

**store-service** uses `RestClient` (injected via `RestClient.Builder`) for synchronous HTTP calls to bank and stock. Spring Boot's auto-configured `RestClient.Builder` includes Micrometer observation interceptors, so W3C trace context headers propagate automatically — no manual wiring needed.

Data is held entirely in `ConcurrentHashMap` + `AtomicLong`/`AtomicInteger`; it resets on restart. Seed data: accounts `ACC001`=$1000, `ACC002`=$500; items `APPLE`=$1.50, `BANANA`=$0.75, `ORANGE`=$2.00; stock 100/200/150 units.

### REST API

| Service | Endpoint | Method | Purpose |
|---|---|---|---|
| store | `GET /store/catalog` | GET | List items with prices |
| store | `/store/buy` | POST | `{accountId, itemId, quantity}` — debits bank, removes stock |
| store | `/store/sell` | POST | `{accountId, itemId, quantity}` — adds stock, credits bank |
| bank | `/bank/debit` | POST | `{accountId, amount}` cents |
| bank | `/bank/credit` | POST | `{accountId, amount}` cents |
| bank | `/bank/balance/{accountId}` | GET | Current balance |
| stock | `/stock/remove` | POST | `{itemId, quantity}` |
| stock | `/stock/add` | POST | `{itemId, quantity}` |
| stock | `/stock/inventory/{itemId}` | GET | Current quantity |

Errors (insufficient funds, unknown item/account, out of stock) return HTTP 422 or 404 with `{"error": "..."}`. Each controller handles its own domain exceptions via `@ExceptionHandler`.

### Code Structure

Each service follows the same layout: `Application` → `controller/` → `service/` → `model/`. The service layer holds all business logic and emits metrics; controllers only delegate and handle exceptions. `config/` contains `OpenTelemetryLogConfig` (wires the OTel SDK into the Logback appender at startup) and, in store-service, `RestClientConfig` (creates the two named `RestClient` beans).

## Observability Stack

| Signal | Path |
|---|---|
| **Metrics** | Each service exposes `/actuator/prometheus`; Prometheus scrapes it |
| **Traces** | Spring → OTLP HTTP → OTel Collector → Tempo (gRPC) |
| **Logs** | Logback `OpenTelemetryAppender` → OTLP HTTP → OTel Collector → Loki |

Trace/span IDs are injected into MDC and appear in every log line: `[service-name,traceId,spanId]`. Grafana datasources are pre-provisioned with trace↔log correlation links (`grafana/provisioning/datasources/datasources.yml`).

OTLP endpoints are configured per-service in `application.yml` (`management.otlp.tracing.endpoint` / `management.otlp.logging.endpoint`); Docker Compose overrides them with environment variables pointing to the `otel-collector` container.

### Custom Metrics

| Metric | Labels | Service |
|---|---|---|
| `bank.balance.cents` (gauge) | `accountId` | bank |
| `bank.debit.count`, `bank.debit.cents` | `accountId` | bank |
| `bank.credit.count`, `bank.credit.cents` | `accountId` | bank |
| `store.buy.count`, `store.buy.failure` | `itemId` | store |
| `store.sell.count`, `store.sell.failure` | `itemId` | store |
| `store.buy.duration`, `store.sell.duration` (timer) | `itemId` | store |

All services also expose the standard Spring Boot / Micrometer metrics (JVM, HTTP server, etc.).

## Key Dependency Notes

- **springdoc**: use `2.x` (Spring Boot 3.x). Version `3.x` requires Spring Boot 4.x.  `spring.mvc.pathmatch.matching-strategy=ant_path_matcher` is required in each service — springdoc 2.x uses a path pattern (`/swagger-ui/**/*swagger-initializer.js`) that Spring Framework 6.2+ rejects with the default parser.
- **otel-instrumentation.version**: must match the OTel SDK version Spring Boot manages. Boot 3.5.0 → `opentelemetry-bom 1.49.0` → use `2.15.0-alpha`. If Spring Boot is upgraded, verify with `mvn dependency:tree | grep opentelemetry-api` and update the property in the root `pom.xml`.
