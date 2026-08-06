# resQeats — Frontend Integration Guide (React + TypeScript)

How to connect the React frontend to this backend. Everything here matches the running server and [BACKEND_SPEC.md](BACKEND_SPEC.md). Copy the snippets; they are production-shaped, not pseudo-code.

---

## 0. Quick facts

| Thing | Value |
|---|---|
| REST base URL (dev) | `http://localhost:8089/api/v1` |
| WebSocket URL (dev) | `ws://localhost:8089/api/v1/realtime?token=<accessToken>` |
| Auth scheme | `Authorization: Bearer <accessToken>` |
| Access token TTL | ~15 min (refresh when it expires) |
| Refresh token TTL | ~30 days (rotated on every refresh) |
| Allowed CORS origins (dev) | `http://localhost:5173`, `http://localhost:3000` |
| Roles | `"customer"` \| `"owner"` |
| IDs | opaque **strings** — never parse them |
| Money | JSON numbers (e.g. `4.5`) |
| Timestamps | ISO-8601 UTC strings → `new Date(str)` |

> ⚠️ **Realtime is a RAW WebSocket, not Socket.IO.** Use the browser's native `WebSocket`. Do **not** install `socket.io-client`. Frames are JSON `{ "event": ..., "data": ... }`. See §9.

---

## 1. Response conventions

**Single resource** → returned directly:
```json
{ "id": "1", "title": "Artisan Sourdough Loaf", ... }
```

**Lists** → pagination envelope:
```json
{ "data": [ ... ], "pagination": { "page": 1, "pageSize": 20, "total": 12, "totalPages": 1 } }
```
(Notifications list additionally has a top-level `unreadCount`.)

**Errors** (all 4xx/5xx) → error envelope. Surface `error.message` to the user; branch on `error.code`:
```json
{ "error": { "code": "INSUFFICIENT_STOCK", "message": "Not enough stock for one or more items.",
  "details": [ { "field": "listingId", "issue": "insufficient stock", "listingId": "1" } ] } }
```

Stable error codes you'll handle: `VALIDATION_ERROR`, `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `INVALID_REFRESH_TOKEN`, `FORBIDDEN`, `NOT_RESOURCE_OWNER`, `EMAIL_TAKEN`, `LISTING_NOT_FOUND`, `RESTAURANT_NOT_FOUND`, `ORDER_NOT_FOUND`, `INSUFFICIENT_STOCK`, `MIXED_RESTAURANT_CART`, `ILLEGAL_TRANSITION`, `INVALID_PRICE`, `FILE_TOO_LARGE` (413), `UNSUPPORTED_MEDIA_TYPE` (415), `INTERNAL_ERROR`.

---

## 2. TypeScript types (`src/types/api.ts`)

```ts
export type Role = 'customer' | 'owner';
export type ListingCategory = 'Bakery' | 'Meals' | 'Produce' | 'Drinks' | 'Desserts' | 'Groceries';
export type ListingStatus = 'active' | 'sold_out' | 'archived';
export type OrderStatus = 'pending' | 'accepted' | 'rejected' | 'preparing' | 'ready' | 'completed' | 'cancelled';
export type NotificationType = 'order_update' | 'new_order';

export interface User {
  id: string;
  name: string;
  email: string;
  role: Role;
  avatarUrl: string | null;
  restaurantId: string | null; // present for owners
  createdAt: string;
}

export interface Restaurant {
  id: string; name: string; category: string; address: string;
  imageUrl: string; rating: number; description: string;
}

export interface FoodListing {
  id: string; restaurantId: string; title: string; description: string;
  category: ListingCategory; imageUrl: string;
  originalPrice: number; discountedPrice: number; quantityAvailable: number;
  expiresAt: string; co2SavedKg: number; status: ListingStatus;
}
export interface ListingWithRestaurant extends FoodListing { restaurant: Restaurant; }

export interface OrderItem {
  listingId: string; title: string; imageUrl: string; unitPrice: number; quantity: number;
}
export interface OrderStatusEvent { status: OrderStatus; at: string; }
export interface Order {
  id: string; customerId: string; customerName: string;
  restaurantId: string; restaurantName: string;
  items: OrderItem[]; total: number; status: OrderStatus;
  statusHistory: OrderStatusEvent[]; pickupTime: string; createdAt: string;
}

export interface Notification {
  id: string; userId: string; type: NotificationType;
  title: string; message: string; orderId: string | null; read: boolean; createdAt: string;
}

export interface SalesReport {
  totalRevenue: number; totalOrders: number; completedOrders: number;
  mealsRescued: number; co2SavedKg: number;
  averageOrderValue: number;            // = totalRevenue / totalOrders (server-computed)
  dailyRevenue: { date: string; revenue: number; orders: number }[];
  topItems: { title: string; quantitySold: number; revenue: number }[];
}

export interface UploadResponse { url: string; }  // POST /uploads

export interface Page<T> {
  data: T[];
  pagination: { page: number; pageSize: number; total: number; totalPages: number };
}
export interface NotificationsPage extends Page<Notification> { unreadCount: number; }

export interface AuthResponse { user: User; accessToken: string; refreshToken: string; }
export interface ApiErrorBody {
  error: { code: string; message: string; details?: { field?: string; issue?: string; listingId?: string }[] };
}
```

---

## 3. Environment config

`.env` (Vite):
```
VITE_API_BASE_URL=http://localhost:8089/api/v1
VITE_WS_URL=ws://localhost:8089/api/v1/realtime
```
For production behind HTTPS use `https://…/api/v1` and `wss://…/api/v1/realtime`. If you run the dev server on a port other than **5173** or **3000**, add that origin to `corsConfigurationSource()` in the backend's `SecurityConfig` (or it'll be blocked by CORS).

---

## 4. Authentication model

- `POST /auth/register` and `POST /auth/login` both return `{ user, accessToken, refreshToken }`.
- Send `Authorization: Bearer <accessToken>` on every protected request.
- When the access token expires you'll get **`401 UNAUTHENTICATED`** — call `POST /auth/refresh` with the refresh token to get a **new pair** (refresh tokens rotate; store the new one). Retry the original request once.
- If refresh fails (**`INVALID_REFRESH_TOKEN`**) → log the user out and redirect to login.
- `POST /auth/logout` (with the refresh token) revokes it. Returns `204`.
- `GET /auth/me` returns `{ user }` — use it to restore the session on app load.

### Token storage
- **accessToken** → keep **in memory** (a module variable); short-lived, avoids most XSS token theft.
- **refreshToken** → `localStorage` so the session survives refresh/reopen. (The backend uses response-body refresh tokens — decision D1 default in the spec was a cookie, but this build returns them in the body, so the client owns them.)

```ts
// src/api/tokenStore.ts
let accessToken: string | null = null;
export const tokenStore = {
  getAccess: () => accessToken,
  setAccess: (t: string | null) => { accessToken = t; },
  getRefresh: () => localStorage.getItem('rq_refresh'),
  setRefresh: (t: string | null) =>
    t ? localStorage.setItem('rq_refresh', t) : localStorage.removeItem('rq_refresh'),
  setPair: (access: string, refresh: string) => { accessToken = access; localStorage.setItem('rq_refresh', refresh); },
  clear: () => { accessToken = null; localStorage.removeItem('rq_refresh'); },
};
```

---

## 5. HTTP client with auto-refresh (`src/api/client.ts`)

Axios with (a) a request interceptor that attaches the Bearer token and (b) a response interceptor that transparently refreshes on `401` and retries once, with single-flight so concurrent 401s share one refresh.

```ts
import axios, { AxiosError, AxiosRequestConfig } from 'axios';
import { tokenStore } from './tokenStore';

const api = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL });

// raw client (no interceptors) for the refresh call itself, to avoid loops
const raw = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL });

api.interceptors.request.use((config) => {
  const t = tokenStore.getAccess();
  if (t) config.headers.Authorization = `Bearer ${t}`;
  return config;
});

let refreshing: Promise<string> | null = null;
async function refreshAccessToken(): Promise<string> {
  if (!refreshing) {
    const rt = tokenStore.getRefresh();
    if (!rt) throw new Error('no refresh token');
    refreshing = raw
      .post('/auth/refresh', { refreshToken: rt })
      .then((res) => {
        tokenStore.setPair(res.data.accessToken, res.data.refreshToken);
        return res.data.accessToken as string;
      })
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

// callback the AuthContext registers so a hard logout can clear app state
let onAuthFailure: () => void = () => {};
export const setAuthFailureHandler = (fn: () => void) => { onAuthFailure = fn; };

api.interceptors.response.use(
  (r) => r,
  async (error: AxiosError) => {
    const original = error.config as AxiosRequestConfig & { _retried?: boolean };
    const status = error.response?.status;
    const code = (error.response?.data as any)?.error?.code;
    const isAuthEndpoint = original.url?.startsWith('/auth/');

    if (status === 401 && code === 'UNAUTHENTICATED' && !original._retried && !isAuthEndpoint) {
      original._retried = true;
      try {
        const token = await refreshAccessToken();
        original.headers = { ...original.headers, Authorization: `Bearer ${token}` };
        return api(original);
      } catch {
        tokenStore.clear();
        onAuthFailure();
      }
    }
    return Promise.reject(error);
  }
);

// Normalize backend errors to a thrown Error carrying code + details.
export function toApiError(e: unknown): { code: string; message: string; details?: any[] } {
  const body = (e as AxiosError)?.response?.data as any;
  if (body?.error) return body.error;
  return { code: 'NETWORK_ERROR', message: 'Could not reach the server.' };
}

export default api;
```

---

## 6. API modules (replaces the mock `src/mocks/*.ts`)

Each mock module maps 1:1 to a real module. Function names kept close to the originals so contexts/components don't change.

### `src/api/authApi.ts`
```ts
import api from './client';
import { tokenStore } from './tokenStore';
import { AuthResponse, User } from '../types/api';

export const authApi = {
  async register(input: {
    name: string; email: string; password: string; role: 'customer' | 'owner';
    // for owners: restaurant.name + address required; category is OPTIONAL (server defaults it)
    restaurant?: { name: string; address: string; category?: string };
  }): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/auth/register', input);
    tokenStore.setPair(data.accessToken, data.refreshToken);
    return data;
  },
  async login(email: string, password: string): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/auth/login', { email, password });
    tokenStore.setPair(data.accessToken, data.refreshToken);
    return data;
  },
  async getSession(): Promise<User> {           // replaces authApi.getSession
    const { data } = await api.get<{ user: User }>('/auth/me');
    return data.user;
  },
  async logout(): Promise<void> {
    const rt = tokenStore.getRefresh();
    try { await api.post('/auth/logout', { refreshToken: rt }); } finally { tokenStore.clear(); }
  },
};
```

### `src/api/listingsApi.ts`
```ts
import api from './client';
import { ListingWithRestaurant, Page, Restaurant } from '../types/api';

export const listingsApi = {
  listAll(params: {
    category?: string; search?: string; maxPrice?: number;
    sort?: 'expiringSoon' | 'priceAsc' | 'priceDesc' | 'newest';
    page?: number; pageSize?: number;
  } = {}) {
    return api.get<Page<ListingWithRestaurant>>('/listings', { params }).then((r) => r.data);
  },
  getById(id: string) {
    return api.get<ListingWithRestaurant>(`/listings/${id}`).then((r) => r.data);
  },
  restaurants(params: { category?: string; search?: string; page?: number; pageSize?: number } = {}) {
    return api.get<Page<Restaurant>>('/restaurants', { params }).then((r) => r.data);
  },
  restaurant(id: string) {
    return api.get<Restaurant>(`/restaurants/${id}`).then((r) => r.data);
  },
  restaurantListings(id: string, params: { page?: number; pageSize?: number } = {}) {
    return api.get<Page<ListingWithRestaurant>>(`/restaurants/${id}/listings`, { params }).then((r) => r.data);
  },
};
```

### `src/api/ownerListingsApi.ts`
```ts
import api from './client';
import { FoodListing, Page, ListingCategory, ListingStatus } from '../types/api';

type CreateInput = {
  title: string; description: string; category: ListingCategory; imageUrl?: string;
  originalPrice: number; discountedPrice: number; quantityAvailable: number;
  expiresAt: string; co2SavedKg: number;
};

export const ownerListingsApi = {
  list(params: { page?: number; pageSize?: number } = {}) {
    return api.get<Page<FoodListing>>('/owner/listings', { params }).then((r) => r.data);
  },
  create(input: CreateInput) {
    return api.post<FoodListing>('/owner/listings', input).then((r) => r.data);
  },
  update(id: string, patch: Partial<CreateInput> & { status?: ListingStatus }) {
    return api.patch<FoodListing>(`/owner/listings/${id}`, patch).then((r) => r.data);
  },
  archive(id: string) { return this.update(id, { status: 'archived' }); },
  unarchive(id: string) { return this.update(id, { status: 'active' }); },
  remove(id: string) { return api.delete(`/owner/listings/${id}`).then(() => undefined); },
};
```

### `src/api/ordersApi.ts`
```ts
import api from './client';
import { Order, Page, OrderStatus } from '../types/api';

export const ordersApi = {
  // Customer
  placeOrder(items: { listingId: string; quantity: number }[], pickupTime: string) {
    return api.post<Order>('/orders', { items, pickupTime }).then((r) => r.data);
  },
  listForCustomer(params: { status?: OrderStatus; page?: number; pageSize?: number } = {}) {
    return api.get<Page<Order>>('/orders', { params }).then((r) => r.data);
  },
  getById(id: string) { return api.get<Order>(`/orders/${id}`).then((r) => r.data); },
  cancel(id: string) { return api.post<Order>(`/orders/${id}/cancel`).then((r) => r.data); },

  // Owner
  listForRestaurant(params: { status?: OrderStatus; page?: number; pageSize?: number } = {}) {
    return api.get<Page<Order>>('/owner/orders', { params }).then((r) => r.data);
  },
  ownerGet(id: string) { return api.get<Order>(`/owner/orders/${id}`).then((r) => r.data); },
  accept(id: string) { return api.post<Order>(`/owner/orders/${id}/accept`).then((r) => r.data); },
  reject(id: string) { return api.post<Order>(`/owner/orders/${id}/reject`).then((r) => r.data); },
  updateStatus(id: string, status: 'preparing' | 'ready' | 'completed') {
    return api.post<Order>(`/owner/orders/${id}/status`, { status }).then((r) => r.data);
  },
};
```

### `src/api/reportsApi.ts` & `src/api/notificationsApi.ts`
```ts
import api from './client';
import { SalesReport, NotificationsPage, Notification } from '../types/api';

export const reportsApi = {
  sales(params: { from?: string; to?: string } = {}) {
    return api.get<SalesReport>('/owner/reports/sales', { params }).then((r) => r.data);
  },
};

export const notificationsApi = {
  list(params: { unread?: boolean; page?: number; pageSize?: number } = {}) {
    return api.get<NotificationsPage>('/notifications', { params }).then((r) => r.data);
  },
  markRead(id: string) { return api.patch<Notification>(`/notifications/${id}/read`).then((r) => r.data); },
  markAllRead() { return api.post('/notifications/read-all').then(() => undefined); },
};
```

### `src/api/uploadsApi.ts` — image upload

The owner listing form is a **file picker**. Upload the (downscaled) image to `POST /uploads`, then put the returned public `url` into the listing's `imageUrl` — the DB stores a plain URL string, never a base64 data URL.

```ts
import api from './client';
import { UploadResponse } from '../types/api';

export const uploadsApi = {
  // `file` is a Blob/File — reuse your existing client-side downscale first (saves bandwidth).
  async image(file: Blob): Promise<string> {
    const form = new FormData();
    form.append('file', file);
    const { data } = await api.post<UploadResponse>('/uploads', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return data.url;   // e.g. http://localhost:8089/api/v1/uploads/<id>.jpg — public, no auth to GET
  },
};
```

**Constraints (client should pre-validate to match the server):** `image/jpeg | image/png | image/webp`, max **5 MB**. On violation the server returns `415 UNSUPPORTED_MEDIA_TYPE` or `413 FILE_TOO_LARGE`. The returned `url` is publicly fetchable (served without auth), so `<img src={url}>` works for customers.

**Listing-form flow (replaces the mock's data-URL trick):**
```ts
// ListingFormPage.tsx — on file chosen:
const resized = await fileToResizedBlob(file);       // your existing ~900px downscale, now returning a Blob
const imageUrl = await uploadsApi.image(resized);    // POST /uploads -> public URL
setForm((f) => ({ ...f, imageUrl }));                // then create/update the listing as usual
```
> Migration note: today `src/utils/image.ts::fileToResizedDataUrl` returns a base64 data URL set straight into `imageUrl`. Change it to return a **Blob** and route it through `uploadsApi.image(...)`; only `ListingFormPage.tsx` is affected. The create/update listing calls are unchanged — they still send `imageUrl` as a string.

---

## 7. Session bootstrap & AuthContext

On app load: if a refresh token exists, get a fresh access token, then `/auth/me`.

```tsx
// src/context/AuthContext.tsx (sketch)
import { authApi } from '../api/authApi';
import { tokenStore } from '../api/tokenStore';
import { setAuthFailureHandler } from '../api/client';

export function AuthProvider({ children }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setAuthFailureHandler(() => setUser(null)); // hard logout on refresh failure
    (async () => {
      if (tokenStore.getRefresh()) {
        try {
          // client interceptor will refresh the access token on the first 401,
          // but calling /auth/me directly after a page reload has no access token yet,
          // so prime it: a 401 → interceptor refresh → retry happens automatically.
          const me = await authApi.getSession();
          setUser(me);
        } catch { tokenStore.clear(); }
      }
      setLoading(false);
    })();
  }, []);

  const login = async (email: string, password: string) => {
    const res = await authApi.login(email, password);
    setUser(res.user);
    return res.user;
  };
  const logout = async () => { await authApi.logout(); setUser(null); };

  return <AuthContext.Provider value={{ user, loading, login, logout }}>{children}</AuthContext.Provider>;
}
```

> If you prefer an explicit bootstrap, call `POST /auth/refresh` first to seed the access token, then `/auth/me` — but relying on the interceptor (as above) also works.

---

## 8. Authorization / role-based routing

Read the role from `user.role` (`"customer"` | `"owner"`) — **do not decode the JWT** (its internal claim differs and is an implementation detail).

```tsx
function RequireRole({ role, children }: { role: Role; children: JSX.Element }) {
  const { user, loading } = useAuth();
  if (loading) return <Splash />;
  if (!user) return <Navigate to="/login" />;
  if (user.role !== role) return <Navigate to="/" />;
  return children;
}
// <Route path="/owner/*" element={<RequireRole role="owner"><OwnerApp/></RequireRole>} />
```

Server-side enforcement mirrors this: a customer hitting an owner route (or vice-versa) gets `403 FORBIDDEN`; accessing someone else's resource gets `403 NOT_RESOURCE_OWNER`. Treat both as "not allowed".

---

## 9. Realtime WebSocket (`src/api/realtime.ts`)

**Native WebSocket. Token in the query string. JSON `{event,data}` frames. Server → client only** (all writes go through REST; the socket just pushes updates).

Events:
| Event | Sent to | Payload |
|---|---|---|
| `order:new` | owner of the restaurant | full `Order` |
| `order:updated` | the order's customer **and** the restaurant owner | full `Order` |
| `notification:new` | the recipient | full `Notification` |

```ts
import { tokenStore } from './tokenStore';

type Handler = (data: any) => void;

export class RealtimeClient {
  private ws: WebSocket | null = null;
  private handlers = new Map<string, Set<Handler>>();
  private backoff = 1000;
  private closedByUs = false;

  on(event: 'order:new' | 'order:updated' | 'notification:new', fn: Handler) {
    if (!this.handlers.has(event)) this.handlers.set(event, new Set());
    this.handlers.get(event)!.add(fn);
    return () => this.handlers.get(event)!.delete(fn);
  }

  connect() {
    this.closedByUs = false;
    const token = tokenStore.getAccess();
    if (!token) return; // must be logged in
    const url = `${import.meta.env.VITE_WS_URL}?token=${encodeURIComponent(token)}`;
    this.ws = new WebSocket(url);

    this.ws.onopen = () => {
      this.backoff = 1000;
      // Reconcile anything missed while offline (see §10).
      this.handlers.get('__reconnect__')?.forEach((fn) => fn(null));
    };
    this.ws.onmessage = (ev) => {
      try {
        const { event, data } = JSON.parse(ev.data);
        this.handlers.get(event)?.forEach((fn) => fn(data));
      } catch { /* ignore malformed frame */ }
    };
    this.ws.onclose = () => { if (!this.closedByUs) this.scheduleReconnect(); };
    this.ws.onerror = () => this.ws?.close();
  }

  onReconnect(fn: Handler) { // fired on every successful (re)connect
    if (!this.handlers.has('__reconnect__')) this.handlers.set('__reconnect__', new Set());
    this.handlers.get('__reconnect__')!.add(fn);
    return () => this.handlers.get('__reconnect__')!.delete(fn);
  }

  private async scheduleReconnect() {
    // If the token expired, the handshake is rejected; refresh then reconnect.
    await new Promise((r) => setTimeout(r, this.backoff));
    this.backoff = Math.min(this.backoff * 2, 15000);
    // Optional: proactively refresh the access token here before reconnecting,
    // e.g. by calling your refresh helper, so the new handshake uses a fresh token.
    this.connect();
  }

  disconnect() { this.closedByUs = true; this.ws?.close(); this.ws = null; }
}

export const realtime = new RealtimeClient();
```

**Lifecycle:** connect after login (`realtime.connect()`), disconnect on logout (`realtime.disconnect()`). If the access token expires mid-session the server closes the socket; the reconnect logic should refresh the token first (reuse the refresh helper from §5) so the new `?token=` is valid.

---

## 10. Wiring realtime into contexts (delete the mock timer)

The old mock auto-advanced orders on a timer — **remove that**. Real updates arrive over the socket.

```tsx
// OrdersContext
useEffect(() => {
  const upd = realtime.on('order:updated', (order: Order) =>
    setOrders((prev) => prev.map((o) => (o.id === order.id ? order : o))));
  const neu = realtime.on('order:new', (order: Order) =>       // owner queue
    setOrders((prev) => [order, ...prev.filter((o) => o.id !== order.id)]));

  // On (re)connect, re-fetch active orders to reconcile missed events (§7.5 of the spec).
  const rc = realtime.onReconnect(() => {
    ordersApi.listForCustomer().then((p) => setOrders(p.data)); // or listForRestaurant() for owners
  });
  return () => { upd(); neu(); rc(); };
}, []);
```

```tsx
// NotificationContext
useEffect(() => {
  const off = realtime.on('notification:new', (n: Notification) => {
    setNotifications((prev) => [n, ...prev]);
    setUnreadCount((c) => c + 1);
    // toast(n.title, n.message)
  });
  const rc = realtime.onReconnect(() =>
    notificationsApi.list({ unread: true }).then((p) => { setNotifications(p.data); setUnreadCount(p.unreadCount); }));
  return () => { off(); rc(); };
}, []);
```

Because events are **best-effort hints**, the re-fetch on connect (and on reconnect) is what guarantees consistency — never rely on the socket alone.

---

## 11. Order status → UI

```ts
const STATUS_LABEL: Record<OrderStatus, string> = {
  pending: 'Pending', accepted: 'Accepted', preparing: 'Preparing',
  ready: 'Ready for pickup', completed: 'Completed',
  rejected: 'Rejected', cancelled: 'Cancelled',
};
```
- Customer may **cancel** only while `pending`.
- Owner advances `accepted → preparing → ready → completed` (one step at a time — skipping returns `409 ILLEGAL_TRANSITION`).
- Render the timeline from `order.statusHistory` (`[{status, at}]`).

---

## 12. Cart

Cart stays **client-side** (localStorage per user) — no backend cart endpoints. Enforce a **single-restaurant cart** in the UI; at checkout send `items: [{ listingId, quantity }]` + `pickupTime`. The server rejects mixed-restaurant carts with `409 MIXED_RESTAURANT_CART` and out-of-stock with `409 INSUFFICIENT_STOCK` (the offending `listingId` is in `error.details`).

---

## 13. Error-handling pattern

```ts
import { toApiError } from '../api/client';

try {
  await ordersApi.placeOrder(items, pickup);
} catch (e) {
  const err = toApiError(e);
  if (err.code === 'INSUFFICIENT_STOCK') {
    const badId = err.details?.[0]?.listingId;
    toast.error(`Sorry, an item just sold out.`); // optionally highlight badId
  } else if (err.code === 'MIXED_RESTAURANT_CART') {
    toast.error('Your cart has items from more than one restaurant.');
  } else {
    toast.error(err.message); // message strings are user-safe
  }
}
```

Also mind **rate limits**: 10 auth requests/min and 100 requests/min per IP → a `429` means back off (don't hammer login/refresh in a loop).

---

## 14. Endpoint reference

| Area | Method + Path | Auth | Returns |
|---|---|---|---|
| Register | `POST /auth/register` | public | `{ user, accessToken, refreshToken }` |
| Login | `POST /auth/login` | public | `{ user, accessToken, refreshToken }` |
| Refresh | `POST /auth/refresh` | public | `{ accessToken, refreshToken }` |
| Logout | `POST /auth/logout` | authed | `204` |
| Me | `GET /auth/me` | authed | `{ user }` |
| Browse listings | `GET /listings` | authed | `Page<ListingWithRestaurant>` |
| Listing detail | `GET /listings/{id}` | authed | `ListingWithRestaurant` |
| Restaurants | `GET /restaurants` · `/{id}` · `/{id}/listings` | authed | `Page<Restaurant>` / `Restaurant` / `Page<ListingWithRestaurant>` |
| Owner listings | `GET/POST /owner/listings`, `PATCH/DELETE /owner/listings/{id}` | owner | `Page<FoodListing>` / `FoodListing` / `204` |
| Place order | `POST /orders` | customer | `Order` |
| My orders | `GET /orders` · `/orders/{id}` | customer | `Page<Order>` / `Order` |
| Cancel | `POST /orders/{id}/cancel` | customer | `Order` |
| Owner orders | `GET /owner/orders` · `/{id}` | owner | `Page<Order>` / `Order` |
| Accept/Reject/Advance | `POST /owner/orders/{id}/accept` · `/reject` · `/status` | owner | `Order` |
| Sales report | `GET /owner/reports/sales` | owner | `SalesReport` (incl. `averageOrderValue`) |
| Notifications | `GET /notifications`, `PATCH /{id}/read`, `POST /read-all` | authed | `NotificationsPage` / `Notification` / `204` |
| **Image upload** | `POST /uploads` (multipart, field `file`) | authed | `{ url }` |
| **Image fetch** | `GET /uploads/{file}` | **public** | the image bytes |
| Realtime | `WS /realtime?token=` | token | events |

Query params: listings → `category, search, maxPrice, sort, page, pageSize`; restaurants → `category, search, page, pageSize`; orders → `status, page, pageSize`; notifications → `unread, page, pageSize`; report → `from, to` (YYYY-MM-DD).

---

## 15. Migration checklist (swap mocks → real)

- [ ] Add `src/types/api.ts`, `src/api/*` (client, tokenStore, the api modules, realtime).
- [ ] Point `AuthContext` at `authApi` + session bootstrap (§7); wire `setAuthFailureHandler`.
- [ ] Replace `src/mocks/authApi.ts` → `authApi`, `listingsApi.ts` → `listingsApi`, `ordersApi.ts` → `ordersApi`/owner calls, `reportsApi.ts` → `reportsApi`.
- [ ] Delete the mock's **auto-advance timer**; subscribe `OrdersContext` to `order:new`/`order:updated`.
- [ ] Point `NotificationContext` at `notificationsApi` + `notification:new`; use server `unreadCount`.
- [ ] `realtime.connect()` after login, `realtime.disconnect()` on logout; reconcile on (re)connect.
- [ ] Keep the cart client-side; send `{ items, pickupTime }` at checkout.
- [ ] **Image upload:** change `src/utils/image.ts` to return a Blob and route it through `uploadsApi.image()` in `ListingFormPage.tsx`; set the returned URL into `imageUrl` (no more base64 data URLs).
- [ ] Owner signup: `restaurant.category` is optional now — you can drop it from the form (server defaults it).
- [ ] Reports: use server `averageOrderValue` if present (or keep computing `totalRevenue/totalOrders`); the 7d/30d/All-time selector still filters `dailyRevenue` client-side.
- [ ] Set `VITE_API_BASE_URL` / `VITE_WS_URL`; confirm your dev origin is CORS-allowed (5173/3000).

Demo accounts (dev seed): `customer@resqeats.com` / `owner@resqeats.com`, password `password123`.
