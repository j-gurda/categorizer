# Integration Test Plan

## Overview

Integration tests verify the full stack: REST API → Service Layer → Database + Redis + WireMock (OpenRouter stub).

**Test Infrastructure:**
- Testcontainers: PostgreSQL (seeded with V4 seed data), Redis
- WireMock: Stub OpenRouter AI API
- No Spring context for unit tests; full `@SpringBootTest` for integration

**Naming Convention:** `should___when___` (per CONVENTIONS.md)

---

## Test Categories

### 1. User Management

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 1.1 | `shouldCreateUser_whenValidRequest` | 201 + Location header | POST /api/v1/users |
| 1.2 | `shouldReturn409_whenEmailAlreadyExists` | 409 USER_ALREADY_EXISTS | POST duplicate email |
| 1.3 | `shouldReturn400_whenInvalidEmail` | 400 INVALID_INPUT | POST invalid email format |
| 1.4 | `shouldReturn404_whenUserNotFound` | 404 USER_NOT_FOUND | GET /users/{id} for non-existent |

### 2. Card Management

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 2.1 | `shouldCreateCard_whenUserExists` | 201 + Location, masked PAN | POST /api/v1/cards |
| 2.2 | `shouldReturn404_whenUserNotFoundForCard` | 404 USER_NOT_FOUND | POST card for non-existent user |
| 2.3 | `shouldReturnCard_whenExists` | 200, masked PAN | GET /api/v1/cards/{id} |
| 2.4 | `shouldReturn404_whenCardNotFound` | 404 CARD_NOT_FOUND | GET non-existent card |

### 3. Transaction Flow — Split-Phase Design

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 3.1 | `shouldCreateTransaction_whenHappyPath` | 201, category from AI (WireMock), balance decremented, Redis populated | POST /transactions with valid card |
| 3.2 | `shouldUseCache_whenSameMerchant` | 201, categorySource=CACHE, NO WireMock call | POST same merchant twice |
| 3.3 | `shouldFallbackToOther_whenAiFails` | 201, category=OTHER, categorySource=FALLBACK | WireMock returns 500 |
| 3.4 | `shouldReturn402_whenInsufficientFunds` | 402 INSUFFICIENT_FUNDS, NO Redis write | Amount > card balance |
| 3.5 | `shouldReturn409_whenCardBlocked` | 409 CARD_BLOCKED, NO OpenRouter call | Card status = BLOCKED |
| 3.6 | `shouldReturn400_whenCurrencyMismatch` | 400 CURRENCY_MISMATCH | Card currency ≠ transaction currency |
| 3.7 | `shouldReturn409_whenConcurrentModification` | 409 CONCURRENT_MODIFICATION | Two parallel POSTs, first wins |
| 3.8 | `shouldReturn404_whenCardNotFoundForTransaction` | 404 CARD_NOT_FOUND | POST transaction for non-existent card |

### 4. Transaction Queries

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 4.1 | `shouldReturnTransaction_whenExists` | 200, full transaction data | GET /transactions/{id} |
| 4.2 | `shouldReturn404_whenTransactionNotFound` | 404 TRANSACTION_NOT_FOUND | GET non-existent transaction |
| 4.3 | `shouldReturnPagedTransactions_whenFiltered` | 200, paged results | GET /transactions?cardId=X&category=Y |
| 4.4 | `shouldReturn400_whenCardIdMissing` | 400 INVALID_INPUT | GET /transactions without cardId |
| 4.5 | `shouldReturn404_whenCardMissingForListing` | 404 CARD_NOT_FOUND | GET /transactions?cardId=non-existent |

### 5. Spending Summary

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 5.1 | `shouldReturnSpendingSummary_whenUserHasTransactions` | 200, categories with totals + percentages | GET /users/{id}/summary |
| 5.2 | `shouldReturnEmptySummary_whenNoTransactions` | 200, empty breakdown | User with no transactions |
| 5.3 | `shouldFilterByDateRange` | 200, only transactions in range | GET /users/{id}/summary?from=X&to=Y |
| 5.4 | `shouldReturn400_whenFromAfterTo` | 400 INVALID_INPUT | GET /users/{id}/summary?from=FUTURE&to=PAST |

### 6. Error Handling

| # | Test | Expected | Setup |
|---|------|----------|-------|
| 6.1 | `shouldReturnProblemDetail_whenInvalidInput` | 400, RFC 7807 format, errorCode=INVALID_INPUT | Malformed JSON |
| 6.2 | `shouldIncludeRequestId_whenError` | requestId in response MDC | Any error scenario |

---

## Test Data Setup

- **Seed data** (from V4__seed.sql):
  - Users: `alice@example.com`, `bob@example.com`
  - Cards: 3 cards across users (PLN, EUR, USD)
  - Transactions: 8 transactions across categories

- **Test-specific setup**:
  - Create fresh user/card before each test
  - Use `@Transactional` rollback after each test
  - WireMock mappings reset between tests

---

## Execution

```bash
# Run only integration tests
mvn verify -DskipTests=false

# Or via Failsafe directly
mvn failsafe:integration-test
```

---

## Implementation Notes

- **Base class**: `IntegrationTestBase` extends `AbstractTestcontainersTest` (if exists) or uses `@SpringBootTest`
- **WireMock**: Use `@WireMockTest` or standalone WireMock via `@DynamicPropertySource`
- **Redis**: `@DynamicPropertySource` to override REDIS_HOST/PORT
- **PostgreSQL**: `@DynamicPropertySource` to override DB_URL, DB_USERNAME, DB_PASSWORD
- **Parallel tests**: Use `@DirtiesContext` or separate containers per test class