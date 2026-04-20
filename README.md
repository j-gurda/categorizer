# Smart Transaction Categorizer

A demo project that shows how to integrate an LLM into a real payment
transaction flow. Users open cards, post transactions, and get a spending
summary broken down by category — with merchant names classified automatically
by an AI model on first sight and served from cache on every subsequent hit.

**Not in scope** (deliberately skipped, would be first up in a follow-up):

- Authentication / authorization — every endpoint is open
- Rate limiting and circuit breakers on the OpenRouter call
- Multi-currency FX — each card operates in a single currency
- Event publishing / outbox — transactions are persisted synchronously
- Horizontal-scale concerns (distributed locking, idempotency keys)

### Technical summary

A Spring Boot service (Java 25, virtual threads) that accepts payment
transactions via a REST API, categorizes each merchant using an AI model
(OpenRouter), caches the result in Redis (24 h TTL), persists the transaction
in PostgreSQL, and exposes a per-user spending summary broken down by category.

The core implementation challenge is the split-phase transaction flow: the DB
connection is released before the AI call is made, so a slow or flaky
OpenRouter response never starves the connection pool or holds a write lock.
Connection pools (HikariCP, Jedis, Apache HttpClient) are explicitly sized for
high virtual-thread concurrency. Every service boundary is instrumented with
Micrometer metrics and correlated log traces via a request-scoped MDC.

---

## Architecture at a glance

### Modules

```
 ┌──────────────────────────┐          ┌──────────────────────────┐
 │     categorizer-api      │◀─────────│     categorizer-app      │
 │                          │  depends │                          │
 │  - request DTOs          │          │  - controllers           │
 │  - response DTOs         │          │  - services (decorated)  │
 │  - ErrorCode enum        │          │  - persistence (JPA)     │
 │                          │          │  - infra configs         │
 │  no Spring, no JPA       │          │  - integration tests     │
 └──────────────────────────┘          └──────────────────────────┘
```

The `api` module is the public contract. Clients can depend on it without
pulling in Spring or Hibernate.

### Transaction flow — three phases

```
  POST /api/v1/transactions
           │
           ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ Phase 1 — pre-validate            (read-only DB transaction)│
  │   CardService.validateForTransaction                        │
  │   - card exists, not BLOCKED                                │
  │   - currency matches                                        │
  │   - balance ≥ amount                                        │
  │   → short-lived read tx; DB connection returned immediately │
  └─────────────────────────────────────────────────────────────┘
           │ (no open DB connection past this point)
           ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ Phase 2 — categorize              (no transaction, just I/O)│
  │   CategorizationService.categorize(merchant)                │
  │   - Redis GET merchant:category:{normalised}                │
  │   - miss → OpenRouter chat completion                       │
  │   - AI 5xx / timeout → fallback Category.OTHER              │
  │   - Redis SETEX with TTL (24h default)                      │
  │   → returns CategorizationResult(category, source)          │
  └─────────────────────────────────────────────────────────────┘
           │
           ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ Phase 3 — persist                   (write transaction)     │
  │   TransactionPersister.persist  @Transactional              │
  │   - re-fetch card (TOCTOU re-check)                         │
  │   - debit balance                                           │
  │   - insert transaction                                      │
  │   @Retryable(ObjectOptimisticLockingFailureException)       │
  │   - max 2 attempts, 50 ms backoff                           │
  │   - on recovery: throw CONCURRENT_MODIFICATION (409)        │
  └─────────────────────────────────────────────────────────────┘
           │
           ▼
  HTTP 201 { ..., metadata: { categorySource: AI | CACHE | FALLBACK } }
```

The rationale: the AI call is the slow and flaky leg of the request. Holding a
DB connection across it starves the pool under load; holding a write lock
across it turns every third-party blip into a deadlock window. Splitting the
flow pushes all external I/O into a zero-transaction middle phase and keeps
the two DB phases short enough to be cheap.

### Service decoration

Every business service is wired as a thin stack:

```
  Controller
      │
      ▼
  InstrumentedXxxService (@Primary)   ─┐
      │                                │  ServiceTimer ──▶ Micrometer
      ▼                                │  + MDC (requestId, errorCode)
  DefaultXxxService                   ─┘
      │
      ▼
  Domain repositories / other services
```

The instrumented layer is `@Primary`; the default layer carries the pure
business logic and has no observability imports. Observers
(`TransactionServiceObserver`, `OpenRouterClientObserver`, …) own the Micrometer
meter definitions so every metric has exactly one owner.

---

## Conventions & design principles

This section exists to make the code review cheap — every pattern below is
applied consistently across the codebase.

### 1. Explicit configuration over magic

Every tunable lives in `application.yml` under the `app.*` tree, bound to a
typed `@ConfigurationProperties` record:

- `app.openrouter.*` → `OpenRouterProperties`
- `app.http-clients.clients.*` → `HttpClientsProperties` (keyed by
  `HttpClientUseCase` enum)
- `app.redis.clients.*` → `RedisClientsProperties` (keyed by `RedisClient`
  enum)
- `app.categorization.*` → `CategorizationProperties`

No `@Value` in production code. Each external dependency is registered as a
**named use case** (an enum value) with its own pool, timeouts, and base URL.
Adding a second HTTP client is a YAML entry plus an enum constant; the bean
configuration is already parameterised over the map. The hot path resolves a
`RestClient` by enum key, not by magic string.

### 2. Monitor everything

Every service method is timed, every external call is timed, every error is
counted by `ErrorCode`. The decorator pattern keeps this cross-cutting concern
out of the business logic:

- `service_invocations_seconds{service,method,outcome,errorCode}` — every
  public method on `UserService`, `CardService`, `TransactionService`
- `categorization_invocations_seconds{outcome=AI|CACHE|FALLBACK}` — strategy
  distribution for merchant categorization
- `openrouter_invocations_seconds{outcome,errorCode}` — AI call latency and
  error rate
- `openrouter_tokens_total{type=input|output}` — API cost tracking
- `spring_data_repository_invocations_seconds` — every repository method
- HikariCP, Jedis pool, HttpClient pool, JVM, GC, virtual threads —
  infra-level metrics enumerated in the Metrics section

A correlation id (`requestId`) is attached by a servlet filter at the earliest
possible point, propagated via MDC to every log line, echoed in the response
header, and included in every RFC 7807 error response — so an error report
from a client maps one-to-one to a log trace.

### 3. Virtual Threads + finite pools

The app runs on virtual threads end-to-end (`spring.threads.virtual.enabled`
and `server.tomcat.threads.virtual.enabled`). VTs scale the request dimension
to effectively free, but **connection pools remain finite**. The design
follows from that observation:

- HikariCP sized for high concurrency (`maximum-pool-size=50`,
  `connection-timeout=2 s`, `leak-detection-threshold=30 s`, Postgres-side
  `statement_timeout=3 s`)
- Jedis (not Lettuce) for Redis — Jedis's explicit
  borrow-from-pool / return-to-pool semantics compose cleanly with blocking
  virtual-thread code; Lettuce's async model is a worse fit when the caller is
  already on a cheap VT
- `spring.jpa.open-in-view: false` — no phantom DB connection attached to the
  view layer
- No DB connection is ever held while making an HTTP call to OpenRouter (see
  the three-phase flow above)

### 4. Fail-fast error model

- `ErrorCode` (13 values) lives in the **api module**, not the app module, so
  clients can handle errors programmatically without depending on the runtime
- `CategorizerException` carries a three-way split: an `ErrorCode`, a
  *technical* message (logged, goes into the RFC 7807 `detail`), and a
  `UserMessage` (display-safe, goes into the `userMessage` extension field).
  Technical text never leaks into responses
- The `ErrorCode → HttpStatus` mapping in `GlobalExceptionHandler` is an
  **exhaustive `switch` expression without a `default` branch**. Adding a new
  `ErrorCode` without a status mapping is a **compile error**, not a silent
  500
- Every error response is RFC 7807 `application/problem+json` with
  `errorCode`, `userMessage`, `timestamp`, and `requestId` fields

### 5. Append-only data model

- `transactions` rows are immutable — no `UPDATE` path exists
- Card `balance` is a materialised cache, guarded by a JPA `@Version` field
  (optimistic locking). Concurrent debits race at commit time; the loser
  retries once (50 ms backoff) and, on a second failure, returns HTTP 409
  `CONCURRENT_MODIFICATION`
- Postgres `READ COMMITTED` (the default) is sufficient — we never rely on
  repeatable-read guarantees, and the `@Version` check catches the TOCTOU
  gap. This avoids serialization-failure retries from the DB layer
- Keeps the door open for a later event-sourcing evolution: transactions are
  already the event log

### 6. Testing strategy

Three layers, clearly separated:

| Layer | Goal | Tools | Maven phase |
|---|---|---|---|
| Unit | Logic in isolation, no Spring context | JUnit 5 + Mockito + AssertJ | `mvn test` (Surefire) |
| Repository slice | JPA queries + indexes against real Postgres | `@DataJpaTest` + Testcontainers | `mvn test` |
| Integration | Full app + real dependencies + stubbed 3rd parties | Testcontainers (Postgres, Redis) + WireMock (OpenRouter) + RestAssured | `mvn verify` (Failsafe) |

Integration tests live in a **dedicated source root**
(`categorizer-app/src/integration/java`) registered via
`build-helper-maven-plugin` — they are not mixed into `src/test`. This keeps
`mvn test` fast and makes the distinction obvious in the IDE.

### 7. Build-time safety

`mvn verify` enforces things that are awkward to catch at review time:

- `maven-enforcer-plugin`: `dependencyConvergence` (no transitive version
  skew), `requireJavaVersion=[25,)`, `requireMavenVersion=[3.8,)`,
  `banDuplicatePomDependencyVersions`
- `maven-compiler-plugin` with `-Xlint:all` and `-parameters`
- `spotless-maven-plugin` with **palantir-java-format** — a mis-formatted file
  fails `mvn verify`. Run `mvn spotless:apply` to auto-fix. Imports are
  ordered `java|javax|jakarta, org, com, *`; unused imports are removed; POM
  files are sorted.
- Exhaustive `switch` expressions on every `enum → X` mapping (see §4)
- Testcontainers BOM imported *before* Spring Boot's BOM so its version wins
  deterministically rather than depending on declaration order

---

## Getting Started

### Prerequisites

| Tool | Required version |
|---|---|
| Java | 25 |
| Maven | 3.9+ |
| Docker | 29+ |
| Docker Compose | v5+ |
| OpenRouter API key | [openrouter.ai](https://openrouter.ai) |

### Build

Run the unit tests:

```bash
mvn test
```

Run unit + integration tests (requires Docker for Testcontainers):

```bash
mvn verify
```

`mvn verify` also runs a Spotless formatting check. If it fails, apply the
formatter:

```bash
mvn spotless:apply
```

Package the JAR (skip tests):

```bash
mvn clean package -DskipTests
```

Build the Docker image (JAR must be built first):

```bash
docker build -t categorizer:latest .
```

### Run

Set your OpenRouter API key and start all three services (PostgreSQL, Redis, app):

```bash
export OPENROUTER_API_KEY=your_key_here
docker compose up -d
```

Wait for the app to report healthy (usually under 30 s):

```bash
docker compose ps
```

The app is ready when `categorizer-app` shows `(healthy)`. It listens on **port 8080**.

To stop everything:

```bash
docker compose down
```

---

## Trying it out

The examples below walk through a complete flow: create a user, open a card, post transactions, and inspect the spending summary.

### Create a user

```bash
curl -s -X POST http://localhost:8080/api/v1/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Jan Kowalski","email":"jan@example.com"}' | jq
```

Note the `id` field — you will need it as `USER_ID` below.

### Open a card

```bash
curl -s -X POST http://localhost:8080/api/v1/cards \
  -H "Content-Type: application/json" \
  -d "{\"userId\":\"$USER_ID\",\"initialBalance\":500.00,\"currency\":\"PLN\"}" | jq
```

Note the `id` field — you will need it as `CARD_ID` below.

### Post a transaction (AI categorization)

The first transaction for a merchant name goes to the AI model. The response includes `categorySource: AI`:

```bash
curl -s -X POST http://localhost:8080/api/v1/transactions \
  -H "Content-Type: application/json" \
  -d "{\"cardId\":\"$CARD_ID\",\"merchantName\":\"Biedronka\",\"amount\":35.90,\"currency\":\"PLN\"}" | jq
```

### Post a second transaction for the same merchant (cache hit)

Repeat the same merchant. The category is served from Redis; `categorySource` becomes `CACHE` and the response returns in under 1 ms:

```bash
curl -s -X POST http://localhost:8080/api/v1/transactions \
  -H "Content-Type: application/json" \
  -d "{\"cardId\":\"$CARD_ID\",\"merchantName\":\"Biedronka\",\"amount\":18.40,\"currency\":\"PLN\"}" | jq
```

### Insufficient funds

Attempting to spend more than the card balance returns **HTTP 402**:

```bash
curl -s -X POST http://localhost:8080/api/v1/transactions \
  -H "Content-Type: application/json" \
  -d "{\"cardId\":\"$CARD_ID\",\"merchantName\":\"BigPurchase\",\"amount\":9999.00,\"currency\":\"PLN\"}" | jq
```

### Spending summary

Returns total spend and a per-category breakdown, as a percentage of total:

```bash
curl -s "http://localhost:8080/api/v1/users/$USER_ID/summary?currency=PLN" | jq
```

### List transactions

Paginated, filterable by card, category, date range, and status:

```bash
curl -s "http://localhost:8080/api/v1/transactions?cardId=$CARD_ID&page=0&size=10" | jq
```

### Health and metrics

```bash
# Liveness / readiness
curl -s http://localhost:8080/actuator/health | jq

# Full Prometheus scrape
curl -s http://localhost:8080/actuator/prometheus
```

### API documentation

An interactive Swagger UI is served out of the box:

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI 3 JSON: <http://localhost:8080/v3/api-docs>

springdoc-openapi scans `@RestController` beans and generates schemas from the
Jackson-serializable DTOs in `categorizer-api`. No annotations are maintained
by hand.

---

## Metrics

All metrics are exposed in Prometheus format at `/actuator/prometheus`.

### Infrastructure

| Prefix | What it covers |
|---|---|
| `hikaricp_connections_*` | HikariCP connection pool — active, idle, pending, acquire time, creation time |
| `jdbc_connections_*` | JDBC-level pool summary (active / idle / max / min) |
| `jedis_pool_*` | Jedis (Redis) connection pool — active, idle, waiters |
| `httpcomponents_httpclient_pool_*` | Apache HttpClient pool used for OpenRouter calls |
| `http_server_requests_*` | Every inbound HTTP request — latency histogram + count by URI, method, status |
| `jvm_memory_*`, `jvm_gc_*`, `jvm_threads_*` | Heap / non-heap usage, GC pause times, live and virtual thread counts |
| `process_cpu_usage`, `system_cpu_usage` | CPU utilisation at process and system level |
| `logback_events_total` | Log events by level — useful for alerting on elevated error/warn rates |

### Business

| Metric | Tags | Description |
|---|---|---|
| `service_invocations_seconds` | `service`, `method`, `outcome` (success/error), `errorCode` | Latency and error rate for every public method on `UserService`, `CardService`, `TransactionService` |
| `categorization_invocations_seconds` | `outcome` (AI / CACHE / FALLBACK) | Strategy distribution and latency for merchant categorization |
| `openrouter_invocations_seconds` | `outcome`, `errorCode` | Latency and error rate of HTTP calls to the OpenRouter API |
| `openrouter_tokens_total` | `type` (input / output) | Cumulative token consumption; use this to track API cost |
| `spring_data_repository_invocations_seconds` | `repository`, `method`, `state`, `exception` | Auto-instrumented timing for every Spring Data repository method call |

---

## Operations runbook

The production Dockerfile is a slim JRE image. For on-call work the
**debug** image (`categorizer:debug`, built via `mvn package -Pdocker-debug`)
adds `jcmd`, `jstack`, `jmap`, async-profiler, and helper scripts under
`/opt/scripts`. All commands below assume you're running against the debug
image.

### Symptom → first check

| Symptom | First place to look |
|---|---|
| p99 latency climbing on `POST /transactions` | `openrouter_invocations_seconds` p99 + `categorization_invocations_seconds{outcome}` distribution — is AI slow, or is cache hit rate collapsing? |
| HTTP 402s rising | `service_invocations_seconds{service="TransactionService",errorCode="INSUFFICIENT_FUNDS"}` — expected if users are racing their balance; unexpected if it suddenly spikes |
| HTTP 409s on transactions | `errorCode="CONCURRENT_MODIFICATION"` — multiple concurrent debits on the same card; check if a client is retrying too aggressively |
| Hikari exhaustion (`connection-timeout` errors) | `hikaricp_connections_pending` > 0 for > 1 s; inspect threaddump for blocked threads waiting on `getConnection` |
| App becomes unresponsive | Liveness probe (`/actuator/health/liveness`) + threaddump |
| AI calls timing out | `openrouter_invocations_seconds{outcome="error"}` + `httpcomponents_httpclient_pool_*` for pool saturation |

### Diagnostic scripts

Run inside the container (`docker compose exec app bash`):

```bash
/opt/scripts/thread-dump.sh        # dumps to /dumps/threaddump-<ts>.txt
/opt/scripts/heap-dump.sh          # dumps to /dumps/heapdump-<ts>.hprof
/opt/scripts/profile-cpu.sh 30     # 30-second CPU flame graph
/opt/scripts/profile-alloc.sh 30   # 30-second allocation flame graph
```

The `/dumps` directory is bind-mounted into the host via `docker-compose.yml`,
so artefacts survive container restarts and can be pulled off for offline
analysis.

### Actuator endpoints

| Endpoint | Use |
|---|---|
| `/actuator/health` | Overall health + individual indicators (DB, Redis) |
| `/actuator/health/liveness` | Kubernetes liveness probe |
| `/actuator/health/readiness` | Kubernetes readiness probe |
| `/actuator/prometheus` | Metrics scrape endpoint |
| `/actuator/threaddump` | JSON thread dump without shelling in |
| `/actuator/heapdump` | Triggers a heap dump (large — prefer the script) |
| `/actuator/loggers` | Live log-level changes (POST to adjust) |
| `/actuator/configprops` | Effective `@ConfigurationProperties` values |
| `/actuator/env` | Resolved environment + property sources |

### Changing log level at runtime

```bash
curl -s -X POST http://localhost:8080/actuator/loggers/com.gurda.categorizer \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel":"DEBUG"}'
```

Reset with `"configuredLevel": null`.
