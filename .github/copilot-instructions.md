# Copilot instructions (Resqeats backend)

## Project snapshot
- Spring Boot 3.1 + Java 17 (see `pom.xml`).
- Package root: `com.ffms.resqeats` with domain modules like `auth/`, `cart/`, `order/`, `item/`, `merchant/`, `outlet/`, `payment/`, `notification/`, `websocket/`.
- API base path is `server.servlet.context-path: /api/v1` and default port `8089` (see `src/main/resources/application.yml`).

## Dev workflows (Windows-friendly)
- Run tests: `./mvnw test` (or `mvnw.cmd test`).
- Run app (dev profile by default): `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`.
- Switch profiles with `SPRING_PROFILES_ACTIVE=dev|uat|prod` (profile files: `application-dev.yml`, `application-uat.yml`, `application-prod.yml`).

## Security + tenant scoping (critical conventions)
- JWT is parsed **once** in `AuthTokenFilter`; it builds an immutable `ResqeatsSecurityContext`.
  - In services/repositories/controllers: **do not parse JWT**. Use `SecurityContextHolder.getContext()`.
  - Use `@CurrentUser CustomUserDetails` in controllers when you need Spring Security principal.
- JWT signing key comes from `resqeats.app.jwtSecret` and is expected to be Base64 (see `JwtUtils.key()`).
- Multi-tenant scoping is enforced at the persistence layer:
  - `TenantFilterAspect` enables Hibernate filters for repository calls based on the current `ResqeatsSecurityContext`.
  - The aspect only wraps Spring Data repositories under `..repository..` and named `*Repository` — keep new repositories in that package and follow naming.
  - Repositories for tenant-owned entities should extend `BaseScopedRepository` and use `findByIdScoped(...)` / `saveScoped(...)` where appropriate.

## API conventions (controllers + errors)
- Success responses typically wrap payloads in `ApiResponse<T>` (see controllers like `auth/controller/AuthController`).
- Errors are standardized via `GlobalExceptionHandler` returning `ErrorResponse` (includes `correlationId`).
- Prefer bean validation on request DTOs (`@Valid`) and rely on the global handler for consistent 400 payloads.

## Infra / integrations you’ll see
- Redis is used for caching/soft-state (cart/inventory/etc); cache failures should degrade gracefully (see `RedisConfig`).
- Request tracing uses `X-Correlation-ID` and MDC `correlationId` (see `CorrelationIdFilter`, `AuthTokenFilter`).
- Rate limiting is enforced by `RateLimitingFilter` (Bucket4j + Caffeine); tune via `resqeats.ratelimit.*` in `application.yml`.
- WebSockets use STOMP endpoints `/ws` (SockJS) and `/ws-native`; subscriptions are authorized in `WebSocketConfig`.
  - Topic patterns are used heavily (e.g., `/topic/orders/{outletId}`, `/topic/inventory/{outletId}`); keep authorization rules in sync when adding new topics.

## When adding new code
- Keep the module structure consistent: `controller/` → `service/` → `repository/` + `dto/` and `entity/` per domain.
- If you introduce a new tenant-owned entity/repository, ensure it participates in scoping (Hibernate `@Filter*` + `TenantFilterAspect` + `BaseScopedRepository` patterns).
- For manual API testing, use the Postman collections in the repo root (`Resqeats-API.postman_collection.json`).
