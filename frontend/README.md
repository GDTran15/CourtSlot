# CourtSlot frontend

React + TypeScript + Vite. Trang chủ public bằng tiếng Anh, tập trung vào khung giờ sân pickleball; Login và Sign up hiển thị form email/password và nút Google.

## Chạy dự án

```sh
npm install
npm run dev
```

## Router hoạt động thế nào?

1. `src/main.tsx` bọc ứng dụng bằng `BrowserRouter` để React Router quản lý URL và lịch sử điều hướng.
2. `src/App.tsx` khai báo `Routes` và `Route`: `/` → `HomePage`, `/login` → `LoginPage`, `/signup` → `SignUpPage`. URL khác hiển thị thông báo không tìm thấy trang.
3. Dùng `<Link to="/login">Login</Link>` để chuyển trang mà không tải lại toàn bộ ứng dụng. Dùng `<a href="#pickleball">` để nhảy đến một phần trong Home.
4. `LoginPage` và `SignUpPage` dùng chung `components/auth/AuthCard.tsx`, với mode signin hoặc signup. Sign up gọi API đăng ký; Sign in và Google hiện chỉ thông báo chưa kết nối xác thực.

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

Sign up đã kết nối API đăng ký. Chưa có đăng nhập hoặc chức năng đặt sân. Header/footer chỉ được ghép vào Home. Hai trang tài khoản dùng giao diện AuthCard riêng, có liên kết về Home và chuyển giữa hai form.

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


