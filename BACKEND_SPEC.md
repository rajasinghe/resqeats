# resQeats — Backend Specification

**Status:** Draft for implementation
**Audience:** Backend engineers / autonomous coding agents
**Source of truth for data shapes:** the existing frontend at `src/types/index.ts` and `src/mocks/*.ts`. This document is the authoritative contract the backend must fulfil so the frontend can swap its mock layer (`src/mocks/authApi.ts`, `listingsApi.ts`, `ordersApi.ts`, `reportsApi.ts`) for real HTTP + WebSocket calls **without changing any component or context code**.

---

## 1. Purpose & Context

resQeats is a two-sided food-rescue marketplace:

- **Customers** browse surplus food from restaurants, add to a cart, place orders, track order status in real time, receive notifications, and view order history.
- **Restaurant owners** manage food listings (CRUD), receive incoming orders in real time, accept/reject them, advance order status, and view sales/impact reports.

The frontend is already built (React 19 + TypeScript). It currently runs against an in-browser mock (`localStorage`) that simulates network latency and a **fake "auto-advancing" order lifecycle**. The backend must replace that mock with real persistence, real authentication, and **real WebSocket-driven order-status propagation** to both parties.

> **Critical:** The frontend's mock auto-advances orders on a timer (`pending → accepted → preparing → ready`) purely to make the demo feel alive. **The real backend must NOT do this.** Status transitions are driven by explicit restaurant-owner actions (and a few customer actions). See §8.

---

## 2. Recommended Stack (non-binding)

The **contract** below is stack-agnostic. Recommended implementation for consistency:

| Concern | Recommendation |
|---|---|
| Runtime / framework | Node.js + NestJS **or** Express (TypeScript) |
| Database | PostgreSQL (relational; the domain is relational) |
| ORM | Prisma or TypeORM |
| Realtime | **Socket.IO** (rooms, auto-reconnect, ack support). Raw `ws` is acceptable if the event contract in §7 is preserved. |
| Auth | JWT (access + refresh), password hashing via bcrypt/argon2 |
| Validation | zod / class-validator |
| File/image handling | Out of scope for v1 — images are passed as URLs (string). Optional upload endpoint noted in §6.9. |

Agents may choose otherwise, but must preserve: URL paths, JSON field names, enum values, status codes, and WebSocket event names/payloads defined here.

---

## 3. Global Conventions

### 3.1 Base URL & versioning
- REST base path: `/api/v1`
- WebSocket namespace: `/realtime`

### 3.2 Formats
- All request/response bodies are `application/json; charset=utf-8`.
- **Timestamps:** ISO 8601 UTC strings, e.g. `"2026-07-13T14:07:12.000Z"`. (Frontend calls `new Date(...)` on these.)
- **IDs:** opaque strings (UUID v4 recommended). Frontend treats all IDs as strings and never parses them.
- **Money:** JSON numbers in major currency units (e.g. `4.5` = $4.50). Store internally as integer cents or `DECIMAL(10,2)` to avoid float drift; serialize as a number with ≤2 decimals. Currency is USD for v1 (no multi-currency).

### 3.3 Authentication
- Scheme: `Authorization: Bearer <accessToken>` on every protected endpoint.
- Access token: JWT, short-lived (recommend 15–60 min). Claims must include at least: `sub` (userId), `role` (`customer` | `owner`), and for owners `restaurantId`.
- Refresh token: longer-lived (recommend 7–30 days), delivered via response body **or** httpOnly cookie (implementer's choice — see §6.1 open decision).
- WebSocket auth: the access token is passed on connection (see §7.2).

### 3.4 Authorization
- Role-based. See the authorization matrix in §9.
- A user may only read/mutate resources they own (a customer sees only their own orders; an owner sees only their restaurant's orders/listings). Enforce server-side; never trust client-supplied `customerId`/`restaurantId` in bodies — derive identity from the token.

### 3.5 Pagination (list endpoints)
Query params: `?page=1&pageSize=20` (defaults `page=1`, `pageSize=20`, max `pageSize=100`).
Paginated responses use this envelope:
```json
{
  "data": [ /* array of resources */ ],
  "pagination": { "page": 1, "pageSize": 20, "total": 137, "totalPages": 7 }
}
```
Non-paginated reads (single resource, reports) return the resource directly.

### 3.6 Error response format
All 4xx/5xx responses share this shape:
```json
{
  "error": {
    "code": "INVALID_CREDENTIALS",
    "message": "Invalid email or password.",
    "details": [ { "field": "email", "issue": "required" } ]
  }
}
```
- `code`: stable UPPER_SNAKE_CASE machine code (see §10).
- `message`: human-readable; the frontend surfaces this string directly to users, so keep it user-safe.
- `details`: optional array for field-level validation errors.

### 3.7 Standard status codes
`200` OK · `201` Created · `204` No Content · `400` Validation · `401` Unauthenticated · `403` Forbidden (wrong role/owner) · `404` Not Found · `409` Conflict (e.g. duplicate email, insufficient stock, illegal status transition) · `422` Semantic validation · `500` Server error.

---

## 4. Data Models

Field names below **must** match exactly (the frontend consumes them verbatim). "DB-only" fields are persisted but not necessarily returned. `?` = optional/nullable.

### 4.1 User
| Field | Type | Notes |
|---|---|---|
| `id` | string | PK |
| `name` | string | full name |
| `email` | string | unique, case-insensitive |
| `passwordHash` | string | **DB-only, never returned** |
| `role` | enum `customer` \| `owner` | |
| `avatarUrl` | string? | |
| `restaurantId` | string? | present only for owners; FK → Restaurant |
| `createdAt` | timestamp | |
| `updatedAt` | timestamp | DB-only |

**Public user object** (returned by auth/profile endpoints — never includes password):
```json
{
  "id": "u_123",
  "name": "Alex Rivera",
  "email": "customer@resqeats.com",
  "role": "customer",
  "avatarUrl": null,
  "restaurantId": null,
  "createdAt": "2026-07-13T09:00:00.000Z"
}
```

### 4.2 Restaurant
| Field | Type | Notes |
|---|---|---|
| `id` | string | PK |
| `ownerId` | string | FK → User (role owner) |
| `name` | string | |
| `category` | string | primary cuisine/category label |
| `address` | string | free-text for v1 (geocoding out of scope) |
| `imageUrl` | string | cover image URL |
| `rating` | number | 0–5, 1 decimal; computed/aggregate (v1 may seed static) |
| `description` | string | |
| `createdAt` / `updatedAt` | timestamp | DB-only |

### 4.3 FoodListing
| Field | Type | Notes |
|---|---|---|
| `id` | string | PK |
| `restaurantId` | string | FK → Restaurant |
| `title` | string | |
| `description` | string | |
| `category` | enum | `Bakery` \| `Meals` \| `Produce` \| `Drinks` \| `Desserts` \| `Groceries` |
| `imageUrl` | string | |
| `originalPrice` | number | pre-discount price; must be `> discountedPrice` |
| `discountedPrice` | number | rescue price; `≥ 0` |
| `quantityAvailable` | integer | `≥ 0` |
| `expiresAt` | timestamp | pickup/rescue deadline |
| `co2SavedKg` | number | impact metric per unit |
| `status` | enum | `active` \| `sold_out` \| `archived` |
| `createdAt` / `updatedAt` | timestamp | DB-only |

Server rules:
- When `quantityAvailable` reaches `0`, set `status = sold_out` automatically.
- `archived` listings are hidden from customer browse but retained for owner and historical orders.

### 4.4 Order
| Field | Type | Notes |
|---|---|---|
| `id` | string | PK |
| `customerId` | string | FK → User |
| `customerName` | string | denormalized snapshot at order time |
| `restaurantId` | string | FK → Restaurant |
| `restaurantName` | string | denormalized snapshot |
| `items` | OrderItem[] | see §4.5; snapshot of purchased lines |
| `total` | number | server-computed sum of `unitPrice * quantity` |
| `status` | OrderStatus | see §4.7 |
| `statusHistory` | OrderStatusEvent[] | append-only; see §4.6 |
| `pickupTime` | string | human label chosen at checkout, e.g. `"ASAP (15-20 min)"` |
| `createdAt` | timestamp | |
| `updatedAt` | timestamp | DB-only |

> **Single-restaurant orders:** every order belongs to exactly one restaurant. The frontend enforces a single-restaurant cart; the backend must reject an order whose items span multiple restaurants (`409 MIXED_RESTAURANT_CART`).

### 4.5 OrderItem (embedded, snapshotted)
| Field | Type | Notes |
|---|---|---|
| `listingId` | string | FK → FoodListing (reference only; prices are snapshotted) |
| `title` | string | snapshot |
| `imageUrl` | string | snapshot |
| `unitPrice` | number | snapshot of `discountedPrice` at order time |
| `quantity` | integer | `≥ 1` |

Snapshotting is required: if a listing is later edited/deleted, historical orders must remain accurate.

### 4.6 OrderStatusEvent (embedded, append-only)
```json
{ "status": "accepted", "at": "2026-07-13T14:07:25.000Z" }
```
The first element is always `{ "status": "pending", "at": <createdAt> }`. Each transition appends one event. The frontend renders this as a timeline.

### 4.7 OrderStatus (enum)
`pending` · `accepted` · `rejected` · `preparing` · `ready` · `completed` · `cancelled`

Terminal states: `rejected`, `completed`, `cancelled`. See the state machine in §8.

### 4.8 Notification
| Field | Type | Notes |
|---|---|---|
| `id` | string | PK |
| `userId` | string | recipient (FK → User) |
| `type` | enum `order_update` \| `new_order` | |
| `title` | string | user-facing |
| `message` | string | user-facing |
| `orderId` | string? | deep-link target |
| `read` | boolean | |
| `createdAt` | timestamp | |

- `new_order` → sent to the **owner** when a customer places an order.
- `order_update` → sent to the **customer** when their order's status changes.
- Notifications are **persisted** (so a client that missed a live WebSocket event still sees them via `GET /notifications`).

### 4.9 Cart (decision: client-side for v1)
The cart is currently **client-side** (frontend `CartContext`, persisted in `localStorage` per user). For v1 the backend does **not** need cart endpoints — the client sends the full item list at checkout. An optional server-side cart is listed as a future enhancement in §12. If implemented later, it must not change the checkout contract.

---

## 5. Entity Relationships

```
User (owner) 1───1 Restaurant 1───* FoodListing
User (customer) 1───* Order *───1 Restaurant
Order 1───* OrderItem *───1 FoodListing (reference)
User 1───* Notification
```

---

## 6. REST Endpoints

Legend for **Auth**: `public` (no token) · `customer` · `owner` · `authed` (any logged-in user).

### 6.1 Auth

#### `POST /api/v1/auth/register`
Auth: `public`. Creates a user; if `role = owner`, also creates the associated Restaurant.

Request:
```json
{
  "name": "Jane Doe",
  "email": "jane@example.com",
  "password": "min6chars",
  "role": "customer",
  "restaurant": {                     // REQUIRED only when role = "owner", else omit/null
    "name": "Green Leaf Cafe",
    "category": "Meals",
    "address": "123 Market St, San Francisco, CA"
  }
}
```
Response `201`:
```json
{
  "user": { /* public User */ },
  "accessToken": "jwt...",
  "refreshToken": "jwt..."
}
```
Errors: `409 EMAIL_TAKEN`, `400 VALIDATION_ERROR` (weak password, missing restaurant for owner).

Validation:
- `email` unique (case-insensitive), valid format.
- `password` ≥ 6 chars.
- `role ∈ {customer, owner}`.
- when `role = owner`: `restaurant.name`, `restaurant.category`, `restaurant.address` required.

#### `POST /api/v1/auth/login`
Auth: `public`.
Request:
```json
{ "email": "customer@resqeats.com", "password": "password123" }
```
Response `200`: same shape as register (`user`, `accessToken`, `refreshToken`).
Errors: `401 INVALID_CREDENTIALS`.

#### `POST /api/v1/auth/refresh`
Auth: `public` (uses refresh token).
Request: `{ "refreshToken": "jwt..." }` (or httpOnly cookie).
Response `200`: `{ "accessToken": "jwt...", "refreshToken": "jwt..." }` (rotate refresh token).
Errors: `401 INVALID_REFRESH_TOKEN`.

#### `POST /api/v1/auth/logout`
Auth: `authed`. Invalidates the refresh token (server-side revocation list / token version bump).
Response `204`.

#### `GET /api/v1/auth/me`
Auth: `authed`. Returns the current user for session restoration on app load.
Response `200`: `{ "user": { /* public User */ } }`.
Errors: `401`.

> **Frontend mapping:** replaces `authApi.login`, `authApi.register`, `authApi.getSession` (→ `/auth/me`), `authApi.logout`.

> **Open decision (D1):** refresh-token transport — response body vs httpOnly cookie. Cookie is more secure (recommend httpOnly + SameSite=strict) but requires CORS `credentials`. Pick one and document it.

### 6.2 Profile (optional for v1)
#### `PATCH /api/v1/users/me`
Auth: `authed`. Update `name`, `avatarUrl`. Response `200`: `{ "user": {...} }`. (Not consumed by current UI; include if trivial.)

### 6.3 Restaurants

#### `GET /api/v1/restaurants`
Auth: `authed`. List/browse restaurants. Supports `?category=&search=&page=&pageSize=`. Paginated.

#### `GET /api/v1/restaurants/:id`
Auth: `authed`. Single restaurant. Response `200`: Restaurant object. `404 RESTAURANT_NOT_FOUND`.

#### `GET /api/v1/restaurants/:id/listings`
Auth: `authed`. All **active** listings for a restaurant (customer view). Owners use §6.5 to include archived/sold-out. Paginated.

### 6.4 Listings — Customer / Browse

#### `GET /api/v1/listings`
Auth: `authed`. The main browse/search feed. Returns **active** listings with an embedded restaurant summary (the frontend's `ListingWithRestaurant`).

Query params:
| Param | Type | Notes |
|---|---|---|
| `category` | enum | filter by ListingCategory |
| `search` | string | matches title / restaurant name / category |
| `maxPrice` | number | `discountedPrice ≤ maxPrice` |
| `sort` | enum `expiringSoon` \| `priceAsc` \| `priceDesc` \| `newest` | default `newest` |
| `page`, `pageSize` | | pagination |

Response `200` (paginated envelope; each item):
```json
{
  "id": "l1",
  "restaurantId": "r1",
  "title": "Artisan Sourdough Loaf",
  "description": "A perfect crust sourdough loaf, baked this morning.",
  "category": "Bakery",
  "imageUrl": "https://...",
  "originalPrice": 12,
  "discountedPrice": 4.5,
  "quantityAvailable": 6,
  "expiresAt": "2026-07-13T19:00:00.000Z",
  "co2SavedKg": 1.1,
  "status": "active",
  "restaurant": {
    "id": "r1",
    "name": "Tartine Bakery",
    "category": "Bakery",
    "address": "214 Market St, San Francisco, CA",
    "imageUrl": "https://...",
    "rating": 4.8,
    "description": "Artisan sourdough and pastries baked fresh daily."
  }
}
```
> The embedded `restaurant` object is **required** — the frontend's home, browse, and listing-detail screens all read `listing.restaurant.name`.

#### `GET /api/v1/listings/:id`
Auth: `authed`. Single listing **with** embedded `restaurant` (same shape as above). `404 LISTING_NOT_FOUND`.

> **Frontend mapping:** `listingsApi.listAll`, `listByCategory`, `getById`. Category/search/price filters currently done client-side; backend should support them as query params for scalability (frontend can adopt them incrementally).

### 6.5 Listings — Owner CRUD

All require `owner` role and ownership of the target restaurant (`403 NOT_RESTAURANT_OWNER` otherwise).

#### `GET /api/v1/owner/listings`
Auth: `owner`. All listings for the authenticated owner's restaurant, **including** `sold_out` and `archived`. Paginated. (No embedded restaurant needed — it's the owner's own.)

#### `POST /api/v1/owner/listings`
Auth: `owner`. Create a listing.
Request:
```json
{
  "title": "Cinnamon Roll Six-Pack",
  "description": "Six warm cinnamon rolls with cream cheese glaze.",
  "category": "Bakery",
  "imageUrl": "https://...",
  "originalPrice": 18,
  "discountedPrice": 7.5,
  "quantityAvailable": 5,
  "expiresAt": "2026-07-13T20:00:00.000Z",
  "co2SavedKg": 1.0
}
```
Response `201`: the created FoodListing (`status` defaults to `active`).
Validation: `discountedPrice < originalPrice` (`422 INVALID_PRICE`), `quantityAvailable ≥ 0`, `expiresAt` in the future, valid `category`.

#### `PATCH /api/v1/owner/listings/:id`
Auth: `owner`. Partial update (any of the create fields, plus `status`). Response `200`: updated listing. `404 LISTING_NOT_FOUND`, `403`.

#### `DELETE /api/v1/owner/listings/:id`
Auth: `owner`. Remove a listing. Response `204`.
> Recommended: **soft-delete** (set `archived`) if the listing is referenced by orders, to preserve history; hard-delete only if unreferenced. Either way the endpoint returns `204`.

> **Frontend mapping:** `listingsApi.listByRestaurant` (→ `/owner/listings`), `create`, `update`, `remove`. The archive/unarchive toggle in the UI is a `PATCH` with `{ "status": "archived" | "active" }`.

### 6.6 Orders — Customer

#### `POST /api/v1/orders`
Auth: `customer`. Place an order. **The server computes prices and totals from current listing data — do not trust client prices.**

Request (client sends only listing references + quantities + pickup choice):
```json
{
  "items": [
    { "listingId": "l1", "quantity": 2 },
    { "listingId": "l2", "quantity": 1 }
  ],
  "pickupTime": "ASAP (15-20 min)"
}
```
Server behavior (transactional):
1. Resolve every `listingId`; all must belong to the **same** restaurant (`409 MIXED_RESTAURANT_CART`).
2. Validate each `quantity ≤ quantityAvailable` (`409 INSUFFICIENT_STOCK`, include offending `listingId` in `details`).
3. Snapshot `title`, `imageUrl`, `unitPrice = discountedPrice` into OrderItems.
4. Compute `total`.
5. Decrement each listing's `quantityAvailable`; set `sold_out` where it hits 0.
6. Create the order with `status = pending`, `statusHistory = [{pending, now}]`, denormalized `customerName`/`restaurantName`.
7. **Emit `order:new`** to the restaurant's realtime room and **persist + emit** a `new_order` Notification to the owner (see §7).

Response `201`: the full Order object.

#### `GET /api/v1/orders`
Auth: `customer`. The authenticated customer's orders, newest first. Optional `?status=` filter. Paginated (or full list — frontend currently loads all; pagination optional but recommended).

#### `GET /api/v1/orders/:id`
Auth: `customer` (owner-of-order) — must be the order's customer. Response `200`: full Order. `404 ORDER_NOT_FOUND`, `403`.

#### `POST /api/v1/orders/:id/cancel`
Auth: `customer`. Cancel **only while `status = pending`** (before the owner accepts). Transitions to `cancelled`, restocks quantities, emits `order:updated` to both parties + `order_update` notification to... (the customer initiated it; still emit to restaurant room so the owner's queue updates). `409 ILLEGAL_TRANSITION` if not pending.

> **Frontend mapping:** `ordersApi.placeOrder` (→ `POST /orders`), `listForCustomer` (→ `GET /orders`), `getById`. Cancel is available in the UI's order-history/tracking context.

### 6.7 Orders — Owner

All require `owner` role and that the order belongs to the owner's restaurant.

#### `GET /api/v1/owner/orders`
Auth: `owner`. All orders for the owner's restaurant, newest first. Optional `?status=` (e.g. `pending` for the incoming queue). Paginated.

#### `GET /api/v1/owner/orders/:id`
Auth: `owner`. Single order (must belong to owner's restaurant). `404`, `403`.

#### `POST /api/v1/owner/orders/:id/accept`
Auth: `owner`. `pending → accepted`. `409 ILLEGAL_TRANSITION` if not currently `pending`.

#### `POST /api/v1/owner/orders/:id/reject`
Auth: `owner`. `pending → rejected` (terminal). Restock item quantities. `409` if not `pending`.

#### `POST /api/v1/owner/orders/:id/status`
Auth: `owner`. Advance status. Request: `{ "status": "preparing" }`. Allowed forward transitions only (see §8). `409 ILLEGAL_TRANSITION` otherwise.
```
accepted → preparing → ready → completed
```

**Every** owner transition endpoint must, atomically:
1. Append an OrderStatusEvent, update `status` + `updatedAt`.
2. **Emit `order:updated`** to both `user:{customerId}` and `restaurant:{restaurantId}` rooms.
3. **Persist + emit** an `order_update` Notification to the customer.

Response `200`: the updated Order.

> **Frontend mapping:** `ordersApi.listForRestaurant` (→ `/owner/orders`), `accept`, `reject`, `updateStatus`.

### 6.8 Reports (Owner)

#### `GET /api/v1/owner/reports/sales`
Auth: `owner`. Aggregated sales & impact report for the owner's restaurant. Optional `?from=YYYY-MM-DD&to=YYYY-MM-DD` (default: all-time).

Response `200` (shape is exactly the frontend's `SalesReport`):
```json
{
  "totalRevenue": 42.0,
  "totalOrders": 6,
  "completedOrders": 3,
  "mealsRescued": 12,
  "co2SavedKg": 8.4,
  "dailyRevenue": [
    { "date": "2026-07-11", "revenue": 18.0, "orders": 2 },
    { "date": "2026-07-13", "revenue": 24.0, "orders": 4 }
  ],
  "topItems": [
    { "title": "Artisan Sourdough Loaf", "quantitySold": 5, "revenue": 22.5 }
  ]
}
```
Aggregation rules (mirror current frontend logic — adjust if you prefer stricter revenue recognition, but keep field names):
- Include orders whose status is `accepted`, `preparing`, `ready`, or `completed` (i.e. not `pending`/`rejected`/`cancelled`) in revenue and impact.
- `completedOrders` counts only `completed`.
- `mealsRescued` = sum of item quantities across included orders.
- `co2SavedKg` = sum over items of `listing.co2SavedKg * quantity` (rounded to 1 decimal).
- `dailyRevenue` grouped by calendar date (UTC) of `createdAt`, ascending.
- `topItems` grouped by item `title`, sorted by `quantitySold` desc, top 5.

> **Open decision (D2):** revenue recognition. The current frontend counts `accepted+` as revenue. Product may prefer counting only `completed`. Confirm and adjust; keep the response shape identical.

### 6.9 Image upload (optional, future)
`POST /api/v1/uploads` (multipart) → `{ "url": "https://..." }`. Not required for v1 (listings accept URL strings directly).

---

## 7. Realtime / WebSocket Layer

This is the core of the assignment: **order status must propagate live to both the customer and the restaurant owner.** The frontend `OrdersContext` currently fakes this with polling + a timer; it will be switched to a WebSocket subscription. The event contract below is what it will consume.

### 7.1 Transport
- Namespace: `/realtime`.
- Recommended: **Socket.IO**. If using raw WebSocket, replicate the same logical events as JSON frames: `{ "event": "<name>", "data": { ... } }`.

### 7.2 Connection & authentication
- The client connects **after login**, passing the JWT access token in the handshake:
  - Socket.IO: `io('/realtime', { auth: { token: accessToken } })`.
  - Raw ws: `wss://host/realtime?token=<accessToken>`.
- The server validates the token on connect. Invalid/expired → reject the connection with an auth error (`connect_error` in Socket.IO). The client will refresh the token and reconnect.
- On successful connect the server **auto-joins rooms** based on the token claims:
  - `user:{userId}` — for every authenticated user (customer or owner).
  - `restaurant:{restaurantId}` — additionally for owners.
- Clients do **not** manually join rooms (prevents a client from subscribing to another restaurant/user). Room membership is derived entirely from the authenticated identity.

### 7.3 Server → Client events

| Event | Emitted to | When | Payload |
|---|---|---|---|
| `order:new` | `restaurant:{restaurantId}` | a customer places an order | full **Order** |
| `order:updated` | `user:{customerId}` **and** `restaurant:{restaurantId}` | any status change (accept/reject/advance/cancel) | full **Order** |
| `notification:new` | `user:{userId}` | a new Notification is created | full **Notification** |

Payload examples:

`order:new` / `order:updated` → the complete Order object (§4.4), e.g.:
```json
{
  "id": "o_789",
  "customerId": "u_123",
  "customerName": "Sofia Martinez",
  "restaurantId": "r1",
  "restaurantName": "Tartine Bakery",
  "items": [
    { "listingId": "l1", "title": "Artisan Sourdough Loaf", "imageUrl": "https://...", "unitPrice": 4.5, "quantity": 2 }
  ],
  "total": 9.0,
  "status": "accepted",
  "statusHistory": [
    { "status": "pending", "at": "2026-07-13T14:07:12.000Z" },
    { "status": "accepted", "at": "2026-07-13T14:07:25.000Z" }
  ],
  "pickupTime": "In 30 minutes",
  "createdAt": "2026-07-13T14:07:12.000Z"
}
```

`notification:new`:
```json
{
  "id": "n_55",
  "userId": "u_123",
  "type": "order_update",
  "title": "Order update: Tartine Bakery",
  "message": "Your order is now \"Ready for pickup\".",
  "orderId": "o_789",
  "read": false,
  "createdAt": "2026-07-13T14:09:40.000Z"
}
```

> Emitting the **full Order** on `order:updated` (rather than a diff) lets the frontend replace its local copy directly — matches how `OrdersContext` currently works and keeps clients consistent without extra refetches.

### 7.4 Client → Server events
None are required. **All mutations happen over REST** (§6.6/§6.7); the server broadcasts the resulting events. This keeps a single write path, simplifies auth, and avoids duplicating validation.

Optional (only if the team prefers a WS command path) — these must apply identical auth/validation to their REST twins and are purely additive:
`order:accept`, `order:reject`, `order:update_status`, `order:cancel` (payload `{ orderId, status? }`, with Socket.IO ack returning the updated Order or an error). If unsure, **skip these** and use REST.

### 7.5 Delivery semantics & resilience
- Events are **at-least-once, best-effort broadcasts**. They are **hints**, not the source of truth.
- Every event's data is also retrievable via REST (`GET /orders/:id`, `GET /notifications`). On (re)connect, the client re-fetches its active orders + unread notifications to reconcile anything missed while offline. The backend does not need a full replay/outbox for v1, but persisting notifications (§4.8) is what makes recovery possible — this is required.
- Recommend heartbeat/ping (Socket.IO default is fine) and support reconnection with a fresh token.
- **Scaling note:** if running multiple backend instances, back the WebSocket layer with a shared pub/sub (e.g. Redis adapter for Socket.IO) so room broadcasts reach clients connected to any instance.

### 7.6 Realtime coverage of the two required flows
- **Customer order tracking (realtime):** customer is in room `user:{customerId}`; receives `order:updated` on every transition → the tracking screen's status stepper updates live, plus a `notification:new` toast.
- **Owner incoming orders (realtime):** owner is in room `restaurant:{restaurantId}`; receives `order:new` the moment a customer checks out → the incoming-orders queue prepends the order and a toast fires, plus `order:updated` as the order moves through its lifecycle.

---

## 8. Order Status State Machine

```
                 ┌────────────► rejected   (terminal)
                 │  (owner)
   pending ──────┤
     │           └────────────► accepted ──► preparing ──► ready ──► completed  (terminal)
     │  (customer, only while pending)              (owner) (owner)  (owner/customer)
     └────────────► cancelled   (terminal)
```

Transition rules (enforced server-side; any violation → `409 ILLEGAL_TRANSITION`):

| From | To | Allowed actor | Endpoint | Side effects |
|---|---|---|---|---|
| `pending` | `accepted` | owner | `/owner/orders/:id/accept` | emit `order:updated`, notify customer |
| `pending` | `rejected` | owner | `/owner/orders/:id/reject` | restock, emit, notify customer |
| `pending` | `cancelled` | customer | `/orders/:id/cancel` | restock, emit, notify |
| `accepted` | `preparing` | owner | `/owner/orders/:id/status` | emit, notify customer |
| `preparing` | `ready` | owner | `/owner/orders/:id/status` | emit, notify customer |
| `ready` | `completed` | owner (or customer confirm) | `/owner/orders/:id/status` | emit, notify |

- No backward transitions. No skipping (e.g. `accepted → ready` is illegal).
- Terminal states accept no further transitions.
- **Remove the mock auto-advancer:** the frontend's timer-based progression (`src/mocks/ordersApi.ts` `applyAutoProgress`) exists only for the offline demo. Real progression is owner-driven.

> **Open decision (D3):** who completes an order — owner marks `completed`, or the customer confirms pickup, or both. Default: owner marks completed. Confirm with product.

---

## 9. Authorization Matrix

| Resource / action | customer | owner | Ownership check |
|---|---|---|---|
| register / login / refresh | ✅ | ✅ | — |
| `GET /auth/me` | ✅ | ✅ | self |
| browse listings/restaurants | ✅ | ✅ | — |
| place order | ✅ | ❌ | — |
| view own orders | ✅ (own) | ❌ | `order.customerId == me` |
| cancel own pending order | ✅ (own) | ❌ | `order.customerId == me` |
| owner listings CRUD | ❌ | ✅ | `listing.restaurantId == my.restaurantId` |
| owner orders view/accept/reject/status | ❌ | ✅ | `order.restaurantId == my.restaurantId` |
| sales reports | ❌ | ✅ | own restaurant |
| notifications (list/read) | ✅ (own) | ✅ (own) | `notification.userId == me` |

Wrong role → `403 FORBIDDEN`. Right role but not the owner of the resource → `403 NOT_RESOURCE_OWNER`.

---

## 10. Error Codes (stable `code` values)

| HTTP | code | Meaning |
|---|---|---|
| 400 | `VALIDATION_ERROR` | malformed/invalid body (see `details`) |
| 401 | `UNAUTHENTICATED` | missing/invalid access token |
| 401 | `INVALID_CREDENTIALS` | bad email/password on login |
| 401 | `INVALID_REFRESH_TOKEN` | refresh failed |
| 403 | `FORBIDDEN` | wrong role |
| 403 | `NOT_RESOURCE_OWNER` | authenticated but not the owner of the resource |
| 404 | `USER_NOT_FOUND` / `RESTAURANT_NOT_FOUND` / `LISTING_NOT_FOUND` / `ORDER_NOT_FOUND` | |
| 409 | `EMAIL_TAKEN` | duplicate registration email |
| 409 | `INSUFFICIENT_STOCK` | requested qty > available (include `listingId` in `details`) |
| 409 | `MIXED_RESTAURANT_CART` | order items span multiple restaurants |
| 409 | `ILLEGAL_TRANSITION` | disallowed order status change |
| 422 | `INVALID_PRICE` | `discountedPrice >= originalPrice` etc. |
| 500 | `INTERNAL_ERROR` | unexpected |

---

## 11. Functional Requirements → Implementation Traceability

### Customer
| Requirement | Endpoints / events |
|---|---|
| Register and login | `POST /auth/register`, `POST /auth/login`, `GET /auth/me`, `POST /auth/logout` |
| Browse food items from each store | `GET /listings`, `GET /restaurants`, `GET /restaurants/:id/listings` |
| View details of each food item | `GET /listings/:id` |
| Add items to a cart | Client-side (CartContext); no backend needed for v1 (§4.9) |
| Place an order | `POST /orders` (+ emits `order:new`, `new_order` notification) |
| Track order status **realtime** | `GET /orders/:id` + WebSocket `order:updated` in room `user:{customerId}` |
| Receive notifications on order updates | Persisted Notifications + WebSocket `notification:new`; `GET /notifications` |
| See order history | `GET /orders` |

### Restaurant Owner
| Requirement | Endpoints / events |
|---|---|
| Register and login (restaurant account) | `POST /auth/register` (role=owner, creates Restaurant), `POST /auth/login` |
| Add / update / remove food listings | `POST /owner/listings`, `PATCH /owner/listings/:id`, `DELETE /owner/listings/:id`, `GET /owner/listings` |
| View incoming orders + **realtime** notify | `GET /owner/orders?status=pending` + WebSocket `order:new` in room `restaurant:{restaurantId}` + `new_order` notification |
| Accept or reject orders | `POST /owner/orders/:id/accept`, `POST /owner/orders/:id/reject` |
| Update order status | `POST /owner/orders/:id/status` (+ emits `order:updated`) |
| Reports for tracking sales | `GET /owner/reports/sales` |

---

## 12. Notifications Endpoints (supporting the above)

#### `GET /api/v1/notifications`
Auth: `authed`. The authenticated user's notifications, newest first. Optional `?unread=true`. Paginated.
Response: paginated list of Notification objects. Include `unreadCount` alongside (either in `pagination` meta or a top-level field):
```json
{ "data": [ /* Notification[] */ ], "unreadCount": 3, "pagination": { ... } }
```

#### `PATCH /api/v1/notifications/:id/read`
Auth: `authed` (own). Marks one read. `200` updated Notification.

#### `POST /api/v1/notifications/read-all`
Auth: `authed`. Marks all of the user's notifications read. `204`.

> **Frontend mapping:** `NotificationContext` currently stores notifications locally and derives `unreadCount`; it will read from these endpoints and listen for `notification:new` over WebSocket.

---

## 13. Validation Rules Summary

- Email: valid format, unique (case-insensitive).
- Password: ≥ 6 chars (hash with bcrypt/argon2; never store or return plaintext).
- Listing: `discountedPrice < originalPrice`, `discountedPrice ≥ 0`, `quantityAvailable ≥ 0` (integer), `expiresAt` in the future on create, `category` ∈ enum.
- Order: non-empty `items`, each `quantity ≥ 1` (integer) and `≤ quantityAvailable`, all items same restaurant.
- Status transitions: strictly per §8.
- All monetary outputs ≤ 2 decimals.

---

## 14. Non-Functional Requirements

- **Security:** hash passwords; sign JWTs with a strong secret/rotation; validate all input; enforce authz on every resource access; rate-limit auth endpoints; CORS restricted to the frontend origin; never leak `passwordHash`.
- **Concurrency:** order placement and stock decrement must be transactional / atomic to prevent overselling (row lock or conditional update on `quantityAvailable`).
- **Idempotency (nice-to-have):** accept an `Idempotency-Key` header on `POST /orders` to avoid duplicate orders on retry.
- **Observability:** structured logs for auth, order lifecycle transitions, and WebSocket connect/disconnect.
- **Time:** store and emit UTC; let the client localize.
- **Scaling WebSockets:** use a Redis pub/sub adapter if horizontally scaled (§7.5).

---

## 15. Seed Data (for parity with the current demo)

To keep the frontend demo working end-to-end, seed:
- **2 demo users:** `customer@resqeats.com` / `owner@resqeats.com`, both password `password123` (owner linked to restaurant "Tartine Bakery").
- **~6 restaurants** (Tartine Bakery, Burger Lounge, Green Leaf Cafe, Sakura Sushi, Sweet & Co Patisserie, Harvest Grocer).
- **~12 active listings** spread across them and across all six categories, with realistic `expiresAt` (a few hours out), discounts, and `co2SavedKg`.

Exact seed content is available in `src/mocks/db.ts` and can be ported directly.

---

## 16. Open Decisions (please confirm before/while building)

| ID | Decision | Default if unspecified |
|---|---|---|
| D1 | Refresh-token transport: response body vs httpOnly cookie | httpOnly cookie (SameSite=strict) |
| D2 | Revenue recognition in reports: `accepted+` vs `completed`-only | `accepted+` (matches current UI) |
| D3 | Who marks an order `completed` (owner vs customer confirm) | owner |
| D4 | Cart: stay client-side vs add server cart endpoints | client-side for v1 |
| D5 | Realtime transport: Socket.IO vs raw ws | Socket.IO |
| D6 | Pagination on customer/owner order lists (frontend loads all today) | add pagination, frontend adopts incrementally |

---

## 17. Definition of Done (backend)

- [ ] All §6 REST endpoints implemented with the exact paths, JSON field names, enums, and status codes.
- [ ] JWT auth (access + refresh) with role + `restaurantId` claims; `/auth/me` restores session.
- [ ] Role- and ownership-based authorization enforced on every protected route (§9).
- [ ] Order placement is transactional with stock decrement and single-restaurant enforcement.
- [ ] Order status state machine enforced (§8); mock auto-advancer NOT reproduced.
- [ ] WebSocket namespace `/realtime` with token auth, identity-derived rooms, and the three server→client events (§7.3) firing on the correct lifecycle points.
- [ ] Notifications persisted and delivered both via REST and `notification:new`.
- [ ] Sales report endpoint returns the exact `SalesReport` shape.
- [ ] Seed data present so the existing frontend works end-to-end after switching `src/mocks/*` to real calls.
- [ ] Error responses follow the `{ error: { code, message, details? } }` envelope.
```
