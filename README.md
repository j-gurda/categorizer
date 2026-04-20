# Smart Transaction Categorizer

A Spring Boot service that accepts payment transactions, categorizes them using an AI model (via OpenRouter), and caches results in Redis. Exposes a spending-summary endpoint that breaks down spend by category across a user's cards.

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
