# Smart Transaction Categorizer — Implementation Plan

## Overview
Spring Boot 3.4 application for a Zilch BE Java Engineer interview. Demonstrates production-ready infrastructure, observability, concurrency design with Virtual Threads, and a split-phase transaction flow with AI-powered merchant categorization.

---

## Implementation Phases

### Phase 1: Foundation (pom.xml + Build)
**Files:** `pom.xml`

- Spring Boot 3.4.x parent POM
- Java 25, UTF-8
- `<dependencyManagement>` section centralizing ALL dependency versions
- Dependencies: Web, Actuator, Data JPA, Data Redis (Jedis), Validation, Retry, Flyway, PostgreSQL driver, HikariCP, Apache HttpClient 5, Micrometer Prometheus, Lombok, commons-pool2
- Test dependencies: JUnit 5, AssertJ, WireMock standalone 3.x, Testcontainers (1.20.x) for PostgreSQL + Redis
- `maven-enforcer-plugin`: dependencyConvergence, requireJavaVersion=21, requireMavenVersion=3.8+, banDuplicatePomDependencyVersions
- `maven-compiler-plugin`: source/target 21, `-parameters` flag
- `maven-surefire-plugin` + `maven-failsafe-plugin` for unit/integration test separation

### Phase 2: Database Schema (Flyway Migrations)
**Files:** `src/main/resources/db/migration/V1__users.sql` through `V4__seed.sql`

- V1: `users` table — UUID PK, name, email (UNIQUE), created_at
- V2: `cards` table — UUID PK, user_id FK, card_number_masked, status, balance NUMERIC(19,2), currency CHAR(3), version BIGINT, created_at. Index on user_id.
- V3: `transactions` table — UUID PK, card_id FK, merchant_name, amount NUMERIC(19,2), currency CHAR(3), category, status, created_at. Composite indexes for query patterns:
  - `idx_tx_card_created` (card_id, created_at DESC) — paginated listing by card
  - `idx_tx_card_category` (card_id, category) — category filtering + spending summary
  - `idx_tx_card_category_created` (card_id, category, created_at) — category + date range queries
- V4: Seed data — 2 users, 3 cards, 8 transactions

### Phase 3: Infrastructure Configuration
**Files:** `config/` package (6 classes)

1. **DataSourceConfig** — Explicit HikariDataSource bean: maxPool=50, minIdle=10, connectionTimeout=2s, idleTimeout=10s, maxLifetime=30m, leakDetection=30s, statement_timeout=3000ms. Micrometer metrics binding.
2. **RedisConfig** — JedisConnectionFactory with explicit JedisPoolConfig: maxTotal=128, maxIdle=64, minIdle=16, blockWhenExhausted=true, maxWait=2s. RedisTemplate<String, String> bean. Micrometer metrics via JedisPoolStatisticsProvider.
3. **RestClientConfig** — Apache HttpClient 5 PoolingHttpClientConnectionManager: maxTotal=100, defaultMaxPerRoute=50. Timeouts: connect=1s, response=5s, connectionRequest=1s. RestClient bean pointing to OpenRouter base URL. Micrometer instrumentation.
4. **MetricsConfig** — Custom MeterBinder for Jedis pool stats. JVM metrics (memory, GC, threads). Timer registry for transaction flow phases.
5. **WebConfig** — MDC filter: extract/generate X-Request-Id, put in MDC, echo in response header.
6. **RetryConfig** — @EnableRetry configuration.

### Phase 4: Exception Handling
**Files:** `exception/` package (3 classes)

1. **ErrorCode** enum — 13 codes mapping to HTTP statuses
2. **AppException** — RuntimeException with errorCode, userMessage, developerMessage
3. **GlobalExceptionHandler** — @RestControllerAdvice using ProblemDetail (RFC 7807). EnumMap<ErrorCode, HttpStatus> for mapping. MDC enrichment. Never leaks developerMessage. Handles MethodArgumentNotValidException, ConstraintViolationException, generic Exception.

### Phase 5: Domain Model (Entities + Repositories)
**Files:** `model/` package (entities + enums), `repository/` package

- **User** entity — JPA entity with UUID id, name, email, createdAt
- **Card** entity — UUID id, User ManyToOne, cardNumberMasked, CardStatus status, BigDecimal balance, currency, @Version version, createdAt
- **Transaction** entity — UUID id, Card ManyToOne, merchantName, amount, currency, Category category, TransactionStatus status, createdAt
- Enums: Category (9 values), CardStatus (ACTIVE, BLOCKED), TransactionStatus (PENDING, COMPLETED, FAILED)
- **UserRepository**, **CardRepository**, **TransactionRepository** — Spring Data JPA
- **TransactionSpecification** — JPA Specification builder for dynamic filtering (cardId, category, status, dateRange, amountRange)

### Phase 6: Services
**Files:** `service/` package (5 classes)

1. **CategorizationService** — Cache-aside pattern:
   - Normalize merchant name
   - Redis lookup (`merchant:category:{normalized}`)
   - On miss: call OpenRouter via RestClient
   - On AI failure: fallback to OTHER
   - On success: write to Redis with 24h TTL
   - Returns CategorizationResult(category, source=AI|CACHE|FALLBACK)
   - Timed with `transaction.categorization.duration` + outcome tag

2. **TransactionPersister** — Separate @Service bean:
   - `@Transactional` method for Phase 3
   - Re-fetches card, re-validates invariants (TOCTOU protection)
   - Updates balance, inserts transaction
   - `@Retryable(ObjectOptimisticLockingFailureException)` maxAttempts=2, backoff=50ms
   - `@Recover` throws AppException(CONCURRENT_MODIFICATION)

3. **TransactionService** — Split-phase coordinator (NO @Transactional on create):
   - Phase 1: preValidate (readOnly TX) — timed
   - Phase 2: categorize (no TX) — timed
   - Phase 3: persist (via TransactionPersister) — timed
   - Total duration timer

4. **UserService** — CRUD + spending summary aggregation
5. **CardService** — Create card (generate + mask number), get card

### Phase 7: Controllers + DTOs
**Files:** `controller/` package (3 classes), `dto/` package (Java records)

- Request DTOs: CreateUserRequest, CreateCardRequest, CreateTransactionRequest
- Response DTOs: UserResponse, CardResponse, TransactionResponse, SpendingSummaryResponse (with CategoryBreakdown)
- Controllers implement REST API spec from section 10
- All DTOs as Java records with jakarta.validation annotations
- Location headers on 201 responses

### Phase 8: Application Configuration
**Files:** `CategorizerApplication.java`, `src/main/resources/application.yml`, `src/main/resources/logback-spring.xml`

- Main class with @SpringBootApplication, @EnableRetry
- application.yml: virtual threads, actuator endpoints, management config, profiles (default + test)
- Logback: STDOUT ConsoleAppender with pattern including MDC fields

### Phase 9: Unit Tests
**Files:** `src/test/java/.../service/`, `src/test/java/.../exception/`

- CategorizationServiceTest: cache hit, cache miss + AI success, AI failure → fallback, unknown response → OTHER
- TransactionServiceTest: verify split-phase ordering, mock all dependencies
- GlobalExceptionHandlerTest: ErrorCode → HTTP status mapping completeness

### Phase 10: Integration Tests
**Files:** `src/test/java/.../integration/`

- Testcontainers: postgres:16-alpine, redis:7-alpine
- WireMock: stub OpenRouter API
- Test scenarios:
  - Happy path POST /transactions → category resolved, Redis populated, balance updated
  - Same merchant second call → no WireMock hit (cache)
  - WireMock 500 → saved with OTHER
  - Insufficient funds → 402
  - Blocked card → 409
  - Concurrent transactions → one succeeds, one gets 409
  - GET /users/{id}/summary → correct aggregation

### Phase 11: Docker + Operations
**Files:** `Dockerfile`, `Dockerfile.debug`, `docker-compose.yml`, `scripts/`

- Production Dockerfile: multi-stage build, JRE Alpine, JVM tuning flags
- Debug Dockerfile: adds diagnostic tools + async-profiler + shell scripts
- docker-compose.yml: postgres, redis, app services
- Diagnostic scripts: heap-dump.sh, thread-dump.sh, profile-cpu.sh, profile-alloc.sh

### Phase 12: Documentation
**Files:** `README.md`

- Quick Start with curl examples
- Design Decisions (all items from section 17)
- Operations Runbook
- Index rationale

---

## Key Design Decisions

| Decision | Rationale |
|----------|-----------|
| Virtual Threads + large pools | VT scale to millions but connection pools are finite; size pools for high concurrency |
| Jedis over Lettuce | Explicit pooling + VT-friendly blocking model (Lettuce async model conflicts with VT simplicity) |
| Explicit @Bean configs | Full visibility into infrastructure setup; better for interview discussion |
| Split-phase TX flow | Minimize DB lock duration; never hold connections during external I/O (OpenRouter calls) |
| TOCTOU double-check | Between pre-validation and persistence, another thread may have modified the card |
| @Version optimistic locking | External call (AI) incompatible with long-held pessimistic DB locks |
| READ COMMITTED isolation | Postgres default; concurrency handled at app level via @Version; avoids serialization failures |
| Append-only transactions | Immutable records; balance is materialized cache on Card; future ES evolution possible |
| Single AppException | Unified error handling; ErrorCode enum drives both HTTP mapping and logging |
| Maven Enforcer | Catches dependency conflicts early; enforces Java/Maven version compliance |

---

## File Count Estimate
- ~45 Java source files (main)
- ~10 Java test files
- ~4 SQL migrations
- ~5 config/resource files
- ~5 Docker/script files
- ~2 documentation files

## Build Verification
Final step: `mvn verify` must pass with all unit + integration tests green.

---

## TODO

- [ ] **README smoke test** — follow the README Getting Started instructions end-to-end on a clean checkout; verify every curl command works as documented
- [ ] **Code refactoring** — review service and controller layers for any structural improvements; eliminate duplication; tighten visibility modifiers
- [ ] **Address in-code TODOs** — audit all `// TODO` comments (e.g. externalising `max_tokens` / `temperature` in `OpenRouterChatRequest`); resolve or ticket each one
- [ ] **Metrics: add and verify** — add any missing meters (e.g. Hikari pool, Hibernate statistics); hit the app and confirm expected metric names appear under `/actuator/prometheus`
- [ ] **Logging: verify** — run the app and confirm MDC fields (`requestId`, etc.) appear in every log line; check structured JSON output is well-formed under the production log profile
- [ ] **Final code review** — full read-through of all production and test code; check for correctness, edge cases, error handling gaps, and anything that would raise questions in a review
