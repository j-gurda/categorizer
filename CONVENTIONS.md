# Coding Conventions

## 1. Use static imports whenever possible

Prefer static imports over fully-qualified references for:
- Enum constants (`ErrorCode.USER_NOT_FOUND` → `USER_NOT_FOUND`)
- Factory / utility methods (`CategorizationResult.fallback()` → `fallback()`)
- Test helpers (`Assertions.assertThat` → `assertThat`, `Mockito.when` → `when`)

This reduces visual noise and lets the logic speak without repeated class prefixes.

```java
// bad
throw new CategorizerException(ErrorCode.CARD_NOT_FOUND, "...", new UserMessage("..."));
if (card.getStatus() != CardStatus.ACTIVE) { ... }
return CategorizationResult.fromAi(category);

// good
import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.CardStatus.ACTIVE;
import static com.gurda.categorizer.service.CategorizationResult.*;

throw new CategorizerException(CARD_NOT_FOUND, "...", new UserMessage("..."));
if (card.getStatus() != ACTIVE) { ... }
return fromAi(category);
```

## 2. `@Configuration(proxyBeanMethods = false)` on every config class

Avoids CGLIB subclassing overhead. Only omit when one `@Bean` method genuinely needs
to call another `@Bean` method and receive the container-managed singleton — which
should be extremely rare.

```java
// bad
@Configuration
class RedisClientConfiguration { ... }

// good
@Configuration(proxyBeanMethods = false)
class RedisClientConfiguration { ... }
```

## 3. Exhaustive switch on `ErrorCode` — no `default` branch

The `GlobalExceptionHandler.toHttpStatus` switch must cover every `ErrorCode` variant
explicitly. With no `default`, adding a new error code without a corresponding HTTP
status mapping is a **compile error**, not a silent runtime fallback.

```java
// bad — silent gap if a new ErrorCode is added
return switch (code) {
    case CARD_NOT_FOUND -> NOT_FOUND;
    default             -> INTERNAL_SERVER_ERROR;
};

// good — compiler enforces completeness
return switch (code) {
    case INVALID_INPUT, CURRENCY_MISMATCH -> BAD_REQUEST;
    case CARD_NOT_FOUND, USER_NOT_FOUND   -> NOT_FOUND;
    // ... every case listed; no default
};
```

## 4. Wrap user-facing strings in `UserMessage`

Never pass a raw `String` where a `UserMessage` is expected. The distinct type prevents
accidentally leaking a technical exception message into the HTTP response body.

```java
// bad — compile error: String is not UserMessage
throw new CategorizerException(CARD_NOT_FOUND, ex.getMessage(), ex.getMessage());

// good
throw new CategorizerException(
    CARD_NOT_FOUND,
    "db row missing for card " + cardId,          // technical — goes to logs only
    new UserMessage("Card not found.")             // safe — goes to HTTP response
);
```

## 5. JPA entities: protected no-arg constructor, no setters, named domain methods

- Lombok `@NoArgsConstructor(access = AccessLevel.PROTECTED)` — JPA needs it; callers don't.
- No `@Setter` or public setters — state changes happen through intention-revealing methods.
- Domain mutations live on the entity: `debit()`, `block()`, `complete()`, `fail()`.

```java
// bad
card.setStatus(CardStatus.BLOCKED);
card.setBalance(card.getBalance().subtract(amount));

// good
card.block();
card.debit(amount);
```

## 6. Test method names: `should___when___` · body: `// given / // when / // then`

Every test method name follows the pattern `should<ExpectedBehaviour>_when<Condition>`.
Every test body has exactly three commented sections.

```java
// bad
@Test void testCardBlock() { ... }

// good
@Test
void shouldThrowCardBlocked_whenCardIsBlocked() {
    // given
    card.block();

    // when / then
    assertThatThrownBy(() -> service.validateForTransaction(cardId, amount, "PLN"))
            .isInstanceOf(CategorizerException.class);
}
```

## 7. Unit tests must not start a Spring context

Use `@ExtendWith(MockitoExtension.class)` for all service and handler tests.
Testcontainers (`RepositoryTestBase`) is reserved for repository integration tests only.
If you need a Spring context in a test, treat it as a sign the class under test has
too many responsibilities.

## 8. Enum keys for named bean / configuration maps

`String` keys in maps are invisible to the compiler and refactoring tools.
Use dedicated enums (`HttpClientUseCase`, `RedisUseCase`) so a typo is a compile error.

```java
// bad
Map<String, HttpUseCaseProperties> clients;
props.clients().get("OPEN_ROUTER");

// good
Map<HttpClientUseCase, HttpUseCaseProperties> clients;
props.clients().get(OPEN_ROUTER);
```

## 9. Split-phase transaction discipline

Never hold a database connection open during external I/O (Redis, HTTP).

- **Phase 1** — `@Transactional(readOnly = true)` : validate, read state, reject early.
- **Phase 2** — no transaction : call Redis, call AI, do any external work.
- **Phase 3** — `@Transactional` : short write, re-validate inside the TX, commit.

## 10. `@Transactional` only on public methods of Spring beans

Spring's AOP proxy does not intercept `private` or package-private calls made from
within the same class. Annotating such methods with `@Transactional` silently has no
effect. Extract to a separate bean if a nested transactional boundary is needed.

## 11. `@Transactional(readOnly = true)` on every query method

Not merely a performance hint — it prevents accidental dirty writes, allows the
JDBC driver and connection pool to optimise, and communicates intent clearly.
Every repository-calling method that does not write must carry this annotation.

## 12. `categorizer-api` module: only records and `ErrorCode`

The API module must compile without Spring, Lombok, or any application framework.
It contains only:
- Request / response Java records
- The `ErrorCode` enum

Exceptions, services, domain entities, configuration — all belong in `categorizer-app`.

## 13. Package-private visibility for implementation-detail types

Default to the narrowest visibility that still works.
Use `public` only when a type is consumed across package or module boundaries.

```java
// bad — exposes internal wiring detail
public class RedisClientConfiguration { ... }
public record OpenRouterChatRequest(...) { ... }

// good
@Configuration(proxyBeanMethods = false)
class RedisClientConfiguration { ... }          // package-private

record OpenRouterChatRequest(...) { ... }        // package-private
```

## 14. `open-in-view: false` always

The Open Session in View anti-pattern holds a database connection open for the entire
HTTP request lifecycle. It is disabled globally in `application.yml` and must never
be re-enabled.

## 15. Constructor injection only — no `@Autowired` field injection

Use Lombok `@RequiredArgsConstructor` on all Spring-managed classes.
Field injection hides dependencies, complicates testing, and makes the class
harder to instantiate outside a container.

```java
// bad
@Autowired
private UserRepository userRepository;

// good
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    ...
}
```
