# CourtSlot frontend

React + TypeScript + Vite. Trang chủ public bằng tiếng Anh, tập trung vào khung giờ sân pickleball; Login và Sign up hiển thị form email/password và nút Google.

[Xem sơ đồ luồng frontend bằng tiếng Việt](FLOW.vi.md) để lần theo từng thao tác từ giao diện đến API.

Start with the [frontend architecture and learning guide](ARCHITECTURE.md) for diagrams, route maps, public-read and owner-save walkthroughs, and practice exercises.

## Chạy dự án

```sh
npm install
npm run dev
```

## Router hoạt động thế nào?

1. `src/main.tsx` bọc ứng dụng bằng `BrowserRouter` để React Router quản lý URL và lịch sử điều hướng.
2. `src/App.tsx` khai báo `Routes` và `Route`: `/` → `HomePage`, `/login` → `LoginPage`, `/signup` → `SignUpPage`. URL khác hiển thị thông báo không tìm thấy trang.
3. Dùng `<Link to="/login">Login</Link>` để chuyển trang mà không tải lại toàn bộ ứng dụng. Dùng `<a href="#pickleball">` để nhảy đến một phần trong Home.
4. `LoginPage` và `SignUpPage` dùng chung `components/auth/AuthCard.tsx`, với mode signin hoặc signup. Sign up và Sign in đã kết nối backend. Google chưa được kết nối.

Thêm trang mới: tạo component trong `src/pages`, import vào `App.tsx`, rồi thêm `<Route path="/duong-dan" element={<TenPage />} />` bên trong `Routes`.

## Chia component

```text
src/
  main.tsx                    # Khởi tạo React và BrowserRouter
  App.tsx                     # Bảng route
  index.css                   # Style chung
  pages/
    HomePage.tsx               # Ghép các phần của trang chủ
    HomePage.css               # Style landing page và responsive
    LoginPage.tsx              # Trang đăng nhập
    SignUpPage.tsx             # Trang đăng ký
  components/
    layout/
      SiteHeader.tsx           # Logo, menu, Login, Sign up
      SiteFooter.tsx           # Footer
    home/
      HeroSection.tsx          # Giới thiệu và minh họa sân bằng CSS
      PickleballSection.tsx        # Giới thiệu sân và khung giờ pickleball
      JoinSection.tsx          # Lời mời tạo tài khoản
```

Sign up và đăng nhập đã kết nối API. Owner đăng nhập được chuyển đến `/owner`; customer về trang chủ public. Chưa có chức năng đặt sân. Hai trang tài khoản dùng giao diện AuthCard riêng.

## Registration API setup

1. Start the Spring backend on `http://localhost:8080`.
2. Run `npm run dev` and open `/signup` on the URL printed by Vite.
3. Submit an email and password (at least 6 characters).

The form sends `POST /api/v1/auth/sign-up` with JSON `{ "email": "player@example.com", "password": "your-password" }`. A `204 No Content` response displays success and clears the form. Validation and duplicate-email errors are displayed without clearing your entries.

Vite proxies `/api` to the backend, so local development does not require cross-origin requests. To change the backend address, copy `.env.example` to `.env.local`, edit `API_PROXY_TARGET`, and restart Vite. In production, configure your hosting reverse proxy to forward `/api` to the backend; the Vite development proxy is not included in the built files.

## Kiểm tra

```sh
npm run build
npm run lint
npm test
```

Kiểm tra trên trình duyệt: mở `/`, nhấn Login → `/login`, Back → Home, nhấn Sign up → `/signup`; thử tải lại từng URL và kiểm tra Home ở màn hình hẹp.

Khi deploy dùng BrowserRouter, cấu hình hosting trả về `index.html` cho URL frontend như `/login` và `/signup` để truy cập trực tiếp hoặc tải lại trang hoạt động.

Tài liệu: https://reactrouter.com/start/declarative/installation

## Public browsing

Guests and customers can open `/facilities` or select **Browse facilities** from the homepage. The directory includes facility details, courts and weekly hours. `/booking` opens the review page with a selection and redirects to the directory without one. Public court data omits sport and currency. Read the [public browsing guide](docs/public-browsing-guide.md) for routes and implementation details.

Open a facility to see seven dates starting today in its timezone. The schedule disables starts less than 60 minutes away and shows the first available start in facility time. Drag up or down in one court column to select up to four consecutive hours. Alternatively, tap or use Enter or Space on a start time and adjust the duration below the grid. **Refresh availability** rechecks the selection. **Add another time** saves the range while you choose more times at the same facility. **Continue** reviews all selected times and estimated prices.

Sign in as a customer and select **Confirm booking** to reserve. The receipt shows the booking reference and final price. If the response is interrupted, use **Retry booking** on the same review page, even after a reload. This reuses the original request key.

## Owner workspace

**Opening hours** on My facilities now reads and replaces a facility's weekly schedule. It supports seven labelled weekdays, local-time validation, closed days, booking-conflict feedback, closing-all confirmation and guarded save/reload behavior. Inactive facilities display the existing GET limitation and require activation before this editor can load their saved hours. Read the [weekly-hours guide](docs/weekly-hours-guide.md) for the flow and implementation.

Owners can select **Add court** on a facility to create a court with a name, positive court number, sport (Badminton/Pickleball), and price per hour. The form sends `POST /api/v1/court/facility/{facilityId}` and accepts its empty 201 response. Zero prices are allowed. Duplicate court numbers produce contextual feedback. Entries are preserved on failure and repeated submission is blocked while saving. Inactive facilities can also receive courts, with a notice that they remain hidden publicly. Read [the create-court walkthrough](docs/create-court-guide.md) to follow the implementation.

Go to **My facilities → Manage courts → Blackouts** to view or remove a court's blocked periods. Choose **Add blackout** when both the facility and court are active. Select whole hours in the facility timezone and provide a reason of up to 255 characters. The backend checks daylight saving changes and conflicts with confirmed bookings or other blackouts. The list response includes dates and times only. Review the court and interval before confirming removal. If a refresh fails after saving, **Reload blackouts** fetches the list again without resubmitting the change.

Sign in with an existing backend account that has `ROLE_OWNER`. Registration creates a customer account; the frontend does not assign owner permissions.

- `/owner`: owner overview, navigation, and the owner's recently added facilities, including inactive ones.
- `/owner/facilities`: paginated owner-only list with desktop table/mobile cards, timezone/status badges, and a shared create/edit dialog.
- Creation sends name, address, area, and timezone to `POST /api/v1/facility`; validation and duplicate errors preserve the form entries.

Management views use `GET /api/v1/facility/owner/facilities`, which scopes results to the authenticated owner and includes ACTIVE and INACTIVE facilities. The public-list helper remains separate. Edit sends only changed name/address/area/timezone fields to `PATCH /api/v1/facility/{id}`. Values are preserved after validation, permission, missing-resource, duplicate or timezone-history errors. Inactive facilities are edited directly from owner-list records. Activate/Deactivate opens a named confirmation and sends only status to `PATCH /api/v1/facility/{id}/status`, accepting its empty 204 response. Deactivation conflicts explain unfinished confirmed bookings. Successful changes refresh the owner list; a failed refresh retries GET only. There is no delete action.

New facility components use prefixed Tailwind utilities (`tw:`) without Preflight, preserving existing page and form styles. Read [the beginner facility guide](docs/facility-frontend-guide.md) to follow the DTO types, loading hook, page state and list rendering.

Authentication uses the existing sign-in, refresh, me, and logout endpoints. Access tokens remain in memory. Refresh uses the HttpOnly cookie; protected requests retry once after a 401 and never retry a 403. An account change during refresh requires signing in again before a pending operation can proceed. Backend authorization remains authoritative.

The backend refresh cookie is Secure: use HTTPS for deployment and a browser-supported localhost setup for development. Production hosting must forward `/api` to Spring and serve `index.html` for frontend routes including `/owner/facilities`.

Run `npm run test:e2e` for desktop/mobile Playwright checks using Microsoft Edge. These tests mock the existing backend contracts; they do not verify a running database or real cookie delivery. `npm test` covers the API/session helpers, including refresh concurrency and logout races.

Run `npx playwright test --workers=1` for the full browser suite. It covers create/edit/status changes, 422 timezone and 409 booking conflicts, permission loss and missing records, blocked duplicate submission, keyboard dismissal/focus, mobile layouts, pagination preservation, and refresh failure after a successful write. These remain mocked-browser checks, not a real-backend end-to-end run. No backend was listening on the default port 8080 during F4 verification; the guide includes a real-backend smoke checklist for a disposable owner facility.


