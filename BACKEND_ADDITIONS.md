# resQeats — Backend Additions (Delta since the UI changed)

**Purpose:** This is a *gap analysis*, not a re-spec. It lists only what must be **added or adjusted** in the backend beyond the existing [BACKEND_SPEC.md](BACKEND_SPEC.md) and [FRONTEND_INTEGRATION.md](../FRONTEND_INTEGRATION.md), because of recent UI changes. Everything not mentioned here is already covered by those documents and needs no change.

**TL;DR:** Recent UI work was mostly presentational. It introduces exactly **one new required endpoint** (image upload) and **one small contract adjustment** (owner registration no longer sends a restaurant category). Everything else — currency, location, the 3-tab Management Reports — is served by the existing endpoints and data shapes.

---

## 1. Recent UI changes and their backend impact

| # | UI change this session | Backend impact |
|---|---|---|
| 1 | Prices shown in **LKR** (`Rs`), amounts are whole numbers; location label changed to **Colombo** | **None.** Money stays a JSON number; addresses stay strings. Display-only. |
| 2 | Owner "New/Edit listing" form now has an **image file picker** (was a URL text box). It reads the chosen file, downscales it, and currently stores it as a base64 **data URL** in `imageUrl`. | **NEW ENDPOINT REQUIRED** — file upload → hosted URL. See §2. |
| 3 | **Management Reports** split into 3 sub-pages: Sales & Order Summary (C.1), Daily Revenue with a 7d/30d/All-time selector (C.2), Top Selling (C.3) | **None.** Fully served by the existing `GET /owner/reports/sales` → `SalesReport`. See §4. |
| 4 | Extra Tartine Bakery listings + richer seeded orders | **None** (seed data only). Optionally mirror in the backend seed. See §5. |
| 5 | Owner signup collects restaurant **name + address** but **not category** | **SMALL ADJUSTMENT** — make `restaurant.category` optional on register. See §3. |

---

## 2. NEW — Image Upload endpoint (required)

**Why:** The listing form is now a file picker. In the mock, the image is embedded as a `data:image/jpeg;base64,…` URL and saved directly into `FoodListing.imageUrl`. That is fine for `localStorage`, but a real backend must not store multi-KB data URLs in the DB or return them on every listing fetch. The frontend needs somewhere to POST the file and get back a normal hosted URL to put in `imageUrl`.

This was flagged as optional/future in BACKEND_SPEC §6.9 — it is now **required**.

### `POST /api/v1/uploads`
- **Auth:** `owner` (any authenticated user is acceptable; only owners use it today).
- **Body:** `multipart/form-data`, one field: `file` (the image).
- **Constraints:**
  - Content type must be `image/*` (accept at least JPEG, PNG, WebP).
  - Max size **5 MB** (the client pre-validates the same limit and downscales to ~900px before upload, so real payloads are tens of KB).
- **Response `201`:**
  ```json
  { "url": "https://cdn.resqeats.app/uploads/9f3c…​.jpg" }
  ```
  `url` is an absolute (or app-root-relative) URL the client drops straight into the listing's `imageUrl`. It must be publicly fetchable by the browser (behind the CDN/static host, not behind auth) so listing images render for customers.
- **Errors:**
  | HTTP | code | When |
  |---|---|---|
  | 400 | `VALIDATION_ERROR` | no file / empty file |
  | 413 | `FILE_TOO_LARGE` | over 5 MB |
  | 415 | `UNSUPPORTED_MEDIA_TYPE` | not an image type |

  (`FILE_TOO_LARGE` and `UNSUPPORTED_MEDIA_TYPE` are **new** codes to add to the error-code list in BACKEND_SPEC §10 / FRONTEND_INTEGRATION §1.)

### Storage
Any of: local disk served statically, S3/GCS, or Cloudinary/imgix. The only contract is: accept a file, return a stable public URL. Consider stripping EXIF and re-encoding server-side as defense-in-depth.

### Data-model impact
**None to `FoodListing`.** `imageUrl` stays a `string` URL. The create/update listing endpoints (`POST/PATCH /owner/listings`) are unchanged — they still receive `imageUrl` as a URL string; only now that URL comes from `/uploads` instead of being typed in.

### Frontend change that pairs with this (for the migration doc, not implemented here)
- Today: `src/utils/image.ts::fileToResizedDataUrl(file)` → data URL → set as `imageUrl`.
- With backend: keep the client-side downscale (saves bandwidth), then `POST /uploads` the resized Blob, and set `imageUrl` to the returned `url`. `src/features/owner/listings/ListingFormPage.tsx` is the only screen affected.

---

## 3. ADJUSTMENT — `restaurant.category` optional on registration

**Why:** The owner signup form (`SignupPage.tsx`) collects **name** and **address** for the restaurant but does **not** ask for a category. BACKEND_SPEC §6.1 currently lists `restaurant.category` as required.

**Action (pick one):**
- **Recommended:** make `restaurant.category` **optional** on `POST /auth/register`; default it server-side (e.g. `"Meals"`) when omitted. The owner can set a real category later when they create listings.
- Or: the frontend adds a category selector to signup (larger UI change — not planned).

No response-shape change either way.

---

## 4. NO CHANGE — Management Reports (already covered)

The new 3-tab reports UI consumes **only** the existing `SalesReport` object from `GET /owner/reports/sales`. Mapping:

| Report tab | Fields used (all already in `SalesReport`) |
|---|---|
| **C.1 Sales & Order Summary** | `totalRevenue`, `totalOrders`, `completedOrders`, `mealsRescued`, `co2SavedKg` |
| **C.2 Daily Revenue** | `dailyRevenue: [{ date, revenue, orders }]` |
| **C.3 Top Selling** | `topItems: [{ title, quantitySold, revenue }]` |

Notes for the implementer:
- **Period selector (7d / 30d / All time)** is done **client-side** by filtering `dailyRevenue`. So the endpoint should return the **full daily series** (all-time) by default — which the spec already does when `from`/`to` are omitted. The existing optional `from`/`to` query params (BACKEND_SPEC §6.8) remain a valid optimization but are not required for the UI to work.
- **"Average order value"** shown on C.1 is computed on the client as `totalRevenue / totalOrders`. **No new field needed.** (Optional convenience: add `averageOrderValue` to `SalesReport` if you'd rather compute it server-side — the frontend would use it if present.)
- Revenue-recognition rule is unchanged (open decision D2 in BACKEND_SPEC): the mock counts `accepted`/`preparing`/`ready`/`completed` toward revenue, while `completedOrders` counts only `completed`. Keep or tighten as product prefers — shape stays identical.

---

## 5. NO CHANGE — Seed data (optional parity)

To keep the demo identical against the real backend, mirror the current seed:
- **Tartine Bakery (owner demo)** now has 5 active listings: Artisan Sourdough Loaf, Pastry Surprise Bag, Butter Croissant 4-Pack, Country Baguette, Cinnamon Roll Box.
- ~14 orders for that restaurant spread across ~10 days (12 completed, 1 ready, 1 rejected) so the reports render with real data.
- Prices are whole-rupee LKR values; addresses are Colombo.
- Exact values are in `src/mocks/db.ts` and can be ported directly. Purely for demo parity — not a contract requirement.

---

## 6. Consolidated "what to add" checklist

- [ ] **`POST /api/v1/uploads`** — multipart image upload → `{ url }`. (§2)
- [ ] Add error codes **`FILE_TOO_LARGE` (413)** and **`UNSUPPORTED_MEDIA_TYPE` (415)**. (§2)
- [ ] Serve uploaded images from a **public** URL (no auth) so customer listing images load. (§2)
- [ ] Make **`restaurant.category` optional** on `POST /auth/register` (default server-side). (§3)
- [ ] *(Optional)* Add `averageOrderValue` to `SalesReport`. (§4)
- [ ] *(Optional)* Mirror the expanded seed data. (§5)

Nothing else in the UI changed in a way that affects the backend contract. All order lifecycle, realtime WebSocket, auth, listings CRUD, notifications, and cart behavior remain exactly as specified in BACKEND_SPEC.md and FRONTEND_INTEGRATION.md.
