# resQeats — Backend System Architecture

**Status:** Post-cleanup (self-contained, single external dependency: MySQL)
**Contract:** [BACKEND_SPEC.md](BACKEND_SPEC.md) is the authoritative API contract this backend fulfils.

This document describes the architecture **after** the codebase was refactored to the spec model and stripped of everything unnecessary — Google OAuth2, email/OTP, Redis, ShedLock, Envers auditing, and the entire legacy multi-tenant SaaS domain (merchant/outlet/item/cart/payment/geo/inventory).

---

## 1. What this service is

A two-sided food-rescue marketplace API:

- **Customers** browse discounted surplus food, place orders, track status in real time, and receive notifications.
- **Restaurant owners** manage listings (CRUD), receive incoming orders live, accept/reject and advance them, and view sales/impact reports.

Everything is exposed under a single REST surface at `/api/v1` plus one realtime WebSocket namespace.

---

## 2. Tech stack

| Concern | Choice |
|---|---|
| Language / runtime | Java 17, Spring Boot 3.1 |
| Web | Spring MVC (REST) |
| Persistence | Spring Data JPA + Hibernate, **MySQL** |
| Auth | JWT (access + refresh), BCrypt password hashing |
| Realtime | Raw Spring WebSocket (`{event,data}` JSON frames) |
| Validation | Jakarta Bean Validation |
| Rate limiting | Bucket4j + Caffeine (**in-memory**) |
| API docs | springdoc-openapi (Swagger UI) |
| Scheduling | Spring `@Scheduled` (single-instance, no distributed lock) |

### External dependencies
**Only MySQL.** No Redis, no SMTP/mail server, no Google/OAuth identity provider, no other network services. The app boots and runs against a single database.

---

## 3. Module structure

Two clean layers: the **spec domain** (`marketplace.*`) and the **shared infrastructure** it runs on.

### 3.1 Spec domain — `com.ffms.resqeats.marketplace`

Each subpackage is a vertical slice (entity → repository → service → controller → DTOs/mapper).

| Package | Responsibility | Spec |
|---|---|---|
| `auth` | register / login / refresh / logout / me | §6.1 |
| `user` | `PublicUserDto`, `UserMapper`, `SpecRole` (customer↔owner mapping) | §4.1 |
| `restaurant` | Restaurant entity, browse/detail, owner-restaurant resolver | §4.2, §6.3 |
| `listing` | FoodListing entity, customer browse + owner CRUD, search specs | §4.3, §6.4–6.5 |
| `order` | Order aggregate (snapshotted items + append-only status history), customer + owner flows, state machine | §4.4–4.7, §6.6–6.7, §8 |
| `notification` | Persisted notifications, list/read + `notification:new` emit | §4.8, §12 |
| `report` | Aggregated `SalesReport` | §6.8 |
| `realtime` | Raw `/realtime` WebSocket, identity rooms, event broadcast | §7 |
| `seed` | Dev demo data (2 accounts, 6 restaurants, 12 listings) | §15 |
| `web` | Spec envelopes (`PageEnvelope`, `ErrorEnvelope`), `ApiException`, scoped exception handler, `PageParams` | §3.5–3.6 |
| `common` | `MarketplaceEntity` base (Long id + `createdAt`/`updatedAt`) | §3.2 |

### 3.2 Shared infrastructure (retained, cross-cutting)

| Package | Responsibility |
|---|---|
| `user` (entity/enums/repository) | `User` entity + `UserRole`/`UserStatus`; `UserRepository`. Shared by auth. |
| `auth` (entity/repository/service) | `RefreshToken` persistence + `RefreshTokenService` (rotation/revocation). |
| `jwt` | `JwtUtils` (sign/verify), `AuthTokenFilter` (per-request auth), `AuthEntryPointJwt` (401 in spec envelope). |
| `security` | `CustomUserDetails(Service)`, `@CurrentUser`, method-security expression handler + permission evaluator + role hierarchy, `ResqeatsSecurityContext`/`SecurityContextHolder`, RBAC annotations (`@RequireRole`, inert — spec uses `@PreAuthorize`). |
| `config` | `SecurityConfig`, `MethodSecurityConfig`, `AuditConfig` (JPA `createdBy`/`updatedBy`), `RateLimitingFilter`, `RequestLoggingFilter`, `AsyncConfig`, `SchedulingConfig`, `OpenApiConfig`, `JwtConfig`, `AppConfig`. |
| `common` | `common.entity.BaseEntity` (base for `User`/`RefreshToken`), `CommonRepository`/`BaseScopedRepository`, logging (correlation-id filter + aspect), `BusinessException`. |
| `exception` | Legacy `ErrorResponse` envelope + `GlobalExceptionHandler` (fallback for non-marketplace paths) + error hierarchy. |
| `dto.common` | `ErrorResponse` used by the global handler. |
| `validation` | Custom bean-validation annotations/validators. |
| `util` | Password generation helpers, constants. |
| `task` | `TokensPurgeTask` — the only scheduled job (expired refresh-token cleanup). |

> **Two exception handlers, by design:** `marketplace.web.MarketplaceExceptionHandler` (package-scoped, highest precedence) produces the exact spec error envelope for all `/api/v1` business endpoints; the legacy `GlobalExceptionHandler` remains as a safety-net fallback.

---

## 4. Request lifecycle

```
Client ──HTTP──▶ Tomcat (context-path /api/v1)
   │
   ├─ CorrelationIdFilter          (attach/propagate X-Correlation-ID)
   ├─ RateLimitingFilter           (Bucket4j + Caffeine, per-IP)
   ├─ AuthTokenFilter (JWT)         (validate Bearer token → CustomUserDetails + SecurityContext)
   ├─ Spring Security authorization (public paths vs authenticated)
   ▼
Controller (@RestController under /api/v1/…)
   ├─ @PreAuthorize("principal.role == 'CUSTOMER_USER' | 'MERCHANT_USER'")  (exact-role, §9)
   ▼
Service (@Transactional)  ── ownership checks, business rules, state machine
   ├─ Repository (Spring Data JPA) ─▶ MySQL
   ├─ RealtimeService ─▶ WebSocket rooms          (order:new / order:updated / notification:new)
   └─ NotificationService ─▶ persist + emit
   ▼
Response: raw resource | { data, pagination } | 204   (errors: { error: { code, message, details } })
```

---

## 5. Authentication & authorization

- **Identity:** email + password only. Passwords hashed with **BCrypt** (strength 12). No external identity provider.
- **Tokens:** short-lived **JWT access token** (HS512, internal secret; claims `sub`=userId, `role`, `email`) + long-lived **DB-persisted refresh token** (rotated on `/auth/refresh`, revoked on logout).
- **Session restore:** `GET /auth/me` returns the public user object.
- **Roles:** the spec's two roles map onto the retained `UserRole` enum:
  - `customer` ⇄ `CUSTOMER_USER`
  - `owner` ⇄ `MERCHANT_USER`
  (mapping centralised in `marketplace.user.SpecRole`).
- **Authorization:** method-level `@PreAuthorize` with **exact-role** checks (`principal.role == '…'`) — required because the role hierarchy is wired into method security, so `hasRole` alone would let a higher role satisfy a lower one. Ownership (a customer only sees their orders; an owner only their restaurant's) is enforced **server-side in services**, never trusting client-supplied ids.

---

## 6. Realtime architecture (§7)

- **Endpoint:** raw WebSocket at `/realtime` → effective URL `/api/v1/realtime` (context-path). Registered at the low level (`RealtimeConfig` → `SimpleUrlHandlerMapping` + `WebSocketHttpRequestHandler`), **not** `@EnableWebSocket`, so it coexists cleanly with the servlet stack.
- **Handshake auth:** the JWT is passed as `?token=` (or `Authorization: Bearer`); `RealtimeWebSocketHandler` validates it on connect and rejects invalid tokens.
- **Rooms (identity-derived, clients never join manually):**
  - `user:{userId}` — every authenticated user
  - `restaurant:{restaurantId}` — additionally for owners
- **Server → client events** (full payload, `{ "event": …, "data": … }`):
  - `order:new` → restaurant room (on checkout)
  - `order:updated` → customer **and** restaurant rooms (every transition)
  - `notification:new` → the recipient's user room
- **Semantics:** at-least-once, best-effort hints. Everything is also retrievable via REST, so a client reconciles on reconnect. In-memory registry (single instance); a shared pub/sub would be needed to scale horizontally.

---

## 7. Data model

All spec tables are prefixed `mkt_`. IDs are `BIGINT` (auto-increment) internally but **serialized as strings** in every DTO (the frontend treats ids as opaque). Timestamps are ISO-8601 UTC.

```
User (users)                         RefreshToken (refresh_tokens)
  id, name(first_name), email,         id, user_id, token, expires_at, revoked
  password_hash, role, ...

User(owner) 1───1 Restaurant (mkt_restaurant)
                     id, owner_id, name, category, address, image_url, rating, description

Restaurant 1───* FoodListing (mkt_food_listing)
                     id, restaurant_id, title, description, category,
                     original_price, discounted_price, quantity_available,
                     expires_at, co2_saved_kg, status(active|sold_out|archived)

User(customer) 1───* Order (mkt_order) *───1 Restaurant
                     id, customer_id, customer_name, restaurant_id, restaurant_name,
                     total, status, pickup_time
   Order 1───* OrderItem      (mkt_order_item — snapshot: title, image, unit_price, qty, co2)
   Order 1───* OrderStatusEvent(mkt_order_status_event — append-only {status, at})

User 1───* Notification (mkt_notification)
                     id, user_id, type(order_update|new_order), title, message, order_id, is_read
```

Key rules enforced in services:
- Listing `quantityAvailable` hits 0 ⇒ `status = sold_out`; `archived` hidden from browse.
- Order placement is **transactional** with a **row lock** (`SELECT … FOR UPDATE`) on each listing to prevent overselling; items span exactly one restaurant (`409 MIXED_RESTAURANT_CART`); prices/totals computed server-side.

---

## 8. Order state machine (§8)

```
pending ──▶ accepted ──▶ preparing ──▶ ready ──▶ completed   (terminal)
   │  └────▶ rejected                                        (terminal, restock)
   └───────▶ cancelled                                       (terminal, restock)
```

- `accept` / `reject` / `status`-advance are **owner** actions; `cancel` is a **customer** action allowed only while `pending`.
- Any illegal transition ⇒ `409 ILLEGAL_TRANSITION`. There is **no** auto-advancer.
- Every transition atomically: appends a status event, emits `order:updated` to both rooms, and persists + emits an `order_update` notification to the customer.

---

## 9. API surface (all under `/api/v1`)

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/auth/register` | public | register (creates restaurant if owner) |
| POST | `/auth/login` · `/auth/refresh` | public | login / rotate tokens |
| POST | `/auth/logout` · GET `/auth/me` | authed | logout / session restore |
| GET | `/listings` · `/listings/{id}` | authed | browse feed / detail (embedded restaurant) |
| GET | `/restaurants` · `/{id}` · `/{id}/listings` | authed | restaurant browse/detail |
| GET/POST/PATCH/DELETE | `/owner/listings…` | owner | listing CRUD |
| POST | `/orders` · GET `/orders` · `/orders/{id}` · POST `/orders/{id}/cancel` | customer | place / list / get / cancel |
| GET | `/owner/orders…` · POST `…/accept` `…/reject` `…/status` | owner | queue + lifecycle |
| GET | `/owner/reports/sales` | owner | sales & impact report |
| GET/PATCH/POST | `/notifications` · `/{id}/read` · `/read-all` | authed | notifications |
| WS | `/realtime` | token | live order/notification events |

Envelopes: lists → `{ data, pagination }`; single resource → raw object; errors → `{ error: { code, message, details? } }` with stable `UPPER_SNAKE` codes.

---

## 10. Configuration & running

- **Profiles:** `dev` (MySQL localhost, `ddl-auto: update` so `mkt_*` tables auto-create, verbose logging, demo seed), `uat`, `prod` (env-var driven, `ddl-auto: validate`).
- **Run (dev):** ensure MySQL is up (`jdbc:mysql://localhost:3306/resqeats`), then
  `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
- **Demo accounts (dev seed):** `customer@resqeats.com` / `owner@resqeats.com`, password `password123`.
- **Docs:** Swagger UI at `/api/v1/swagger-ui.html` (non-prod).

---

## 11. What was removed and why

| Removed | Reason |
|---|---|
| Google OAuth2 (`security/oauth2`, `spring-boot-starter-oauth2-client`, config) | External identity dependency; login is local email+password |
| Email / OTP (`EmailSender`, OTP entities, mail starter, thymeleaf) | External SMTP dependency; not part of the spec |
| Redis (`RedisConfig`, health indicator, `data-redis` starter) | Only used by legacy cart/inventory/geo + caching (no `@Cacheable`); spec needs none |
| ShedLock (`shedlock-*`, `RedisLockProvider`) | Distributed scheduler lock — unnecessary for a single instance |
| Envers (`spring-data-envers`, `common/model` audited bases) | Revision auditing not required |
| Legacy business domain — `merchant`, `outlet`, `item`, `cart`, `payment`, `geo`, `inventory`, legacy `order`/`notification`, STOMP `websocket` | Built to a different (multi-tenant SaaS) contract; superseded by the `marketplace` slices |
| Legacy tenant scoping (`security/tenant`, `TenantFilterAspect`) | Row-level tenant filters for deleted entities; ran on every repo call for no benefit |

Result: **~219 → 132 Java files**, one clean `/api/v1` surface, one external dependency (MySQL).

> Note: a small amount of general security scaffolding is retained because it is wired into the working auth flow (custom method-security expression handler, `ResqeatsSecurityContext`, RBAC annotations). The RBAC `@RequireRole` aspect is currently inert (the spec endpoints use `@PreAuthorize`) but harmless; it can be removed in a future pass if desired.
