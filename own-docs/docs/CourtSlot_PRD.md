# CourtSlot — Product Requirements Document (PRD)

> **Phiên bản:** 1.0 — AI-ready draft | **Baseline:** CourtSlot v2.0, 19/11/2026 | **Ngày soạn:** 11/12/2026  
> **Trạng thái:** Đề xuất để review, chưa xác nhận mentor, chưa kiểm chứng bằng code/test.  
> **Phạm vi:** Full-stack MVP, 1 developer, 8 tuần / 144 giờ (3 giờ/ngày × 6 ngày/tuần).  
> **Người đọc:** Developer, mentor, coding agent (Cursor, Claude Code, Codex hoặc công cụ tương đương).  
> **Ngôn ngữ:** Tài liệu tiếng Việt; tên code, API, database, README tiếng Anh.

## 0. Cách sử dụng tài liệu

Đây là hợp đồng sản phẩm và kỹ thuật cho việc phát triển CourtSlot theo từng task. Không phải yêu cầu sinh toàn bộ code trong một lần. Các yêu cầu có ID để truy vết tới test và review. Từ MUST nghĩa là bắt buộc trong mức ưu tiên tương ứng; SHOULD là khuyến nghị; MAY là tùy chọn. Không coi ví dụ, đề xuất bổ sung hay giả định là yêu cầu đã được mentor duyệt.

### 0.1 Nguồn và thứ tự ưu tiên

- **[S1]** `CourtSlot_Thiet_Ke_Va_Ke_Hoach_Cuoi.docx` — Project Baseline v2.0, trang 1–13. Nguồn chính cho BR, ERD, database, API, test và roadmap.
- **[S2]** `CourtSlot_De_Xuat_Thiet_Ke_ERD_Redis_Kafka (1).pdf` — Proposal v1.1, trang 1–9. Chỉ bổ sung chi tiết stack, cache, notification/Kafka, testing không mâu thuẫn với S1.
- Các chi tiết do PRD này bổ sung được đánh dấu **[ĐỀ XUẤT]**, cần review. D1–D7 vốn là các quyết định đề xuất trong S1, chưa được xác nhận. Không có file Excel task tracker hoặc email mentor nguyên bản trong hai tài liệu được cung cấp; chỉ dùng thông tin được S1 tổng hợp.

| Chủ đề | S2 (cũ, không triển khai nếu mâu thuẫn) | S1 (baseline dùng trong PRD) |
|---|---|---|
| Mô hình lịch | `court_slots` cố định 60 phút | Availability động, không có `court_slots` |
| Booking | Một slot, một giờ | Một sân, 1–4 giờ, khoảng `[start,end)` |
| Chống trùng | Partial unique theo slot ID | PostgreSQL GiST exclusion theo sân và khoảng thời gian |
| Blackout | Slot OPEN/BLOCKED | `court_blackouts` theo khoảng thời gian |
| Redis | P0 | P1, không chặn MVP |
| API | `/api`, slotId | `/api/v1`, courtId + startsAt + endsAt |
| Kế hoạch | Redis ở tuần 6 bắt buộc | Tuần 6 P1 có điều kiện; ưu tiên CI/E2E |

## 1. Product overview

### 1.1 Problem statement

Việc đặt sân qua điện thoại và tin nhắn làm khách hàng khó biết giờ trống, chủ sân khó quản lý lịch, và có nguy cơ nhận hai lượt đặt chồng nhau. CourtSlot cung cấp một nơi tìm kiếm sân, xem giờ còn trống và xác nhận booking trực tuyến; chủ sân có thể quản lý cơ sở, lịch hoạt động, blackout và booking thuộc quyền sở hữu.

### 1.2 Product goals

- Customer tự tìm sân và đặt/hủy sân mà không cần liên hệ chủ sân để xác nhận thủ công.
- Owner kiểm soát được tài nguyên và lịch của cơ sở mình, không xem/chỉnh dữ liệu của owner khác.
- PostgreSQL đảm bảo không có hai booking CONFIRMED overlap trên cùng sân, kể cả khi đồng thời.
- Retry sau lỗi mạng không tạo booking thứ hai cho cùng ý định đặt sân.
- Portfolio chứng minh năng lực full-stack, REST, database constraints, transaction, concurrency, DST, security, automated testing, CI và deployment.

### 1.3 Success criteria (release gates, chưa phải kết quả đo)

| ID | Chỉ số/điều kiện | Mục tiêu nghiệm thu |
|---|---|---|
| KPI-01 | Double booking | 0 cặp CONFIRMED overlap cùng court; test 20 request cùng khoảng với key riêng: 1 tạo, 19 conflict |
| KPI-02 | Idempotency | Same key + same normalized payload chỉ có 1 booking; replay cùng ID |
| KPI-03 | Authorization | Tất cả test sai role/ownership bị từ chối, không có mutation trái quyền |
| KPI-04 | Customer/Owner journeys | Hai luồng E2E chính chạy thành công trên UI thật |
| KPI-05 | Release | Migration PostgreSQL sạch; CI xanh; demo cloud + smoke test; README và test report |
| KPI-06 | Redis (P1) | Có số đo p95, query count, hit rate trước/sau; fallback DB khi outage. Không đặt ngưỡng latency chưa có baseline |

Không có mục tiêu DAU, doanh thu, SLA uptime hay số lượng người dùng thực tế trong nguồn. Không bịa các chỉ số này.

## 2. Users, roles và scope

| Role | Nhu cầu | Quyền |
|---|---|---|
| PUBLIC (guest, không phải role DB) | Tìm sân, xem giờ trống, đăng ký/đăng nhập | Chỉ đọc thông tin công khai ACTIVE |
| CUSTOMER | Đặt, hủy, xem lịch sử và giá đã chốt | Public + thao tác booking của chính mình |
| OWNER | Quản lý facility, court, hours, blackout; theo dõi booking | Public + tài nguyên thuộc owner mình; không được đặt với role OWNER |

MVP có hai role DB `CUSTOMER`, `OWNER`. Không có ADMIN. Role và identity lấy từ authentication đã xác thực; không lấy ownerId/customerId từ request để cấp quyền. **[ĐỀ XUẤT]** Owner tự đăng ký như proposal v1.1, không có quy trình xác minh chủ sân; chỉ dùng trong phạm vi demo và cần review D1–D7/UI trước khi public production.

### 2.1 Scope matrix

| Priority | Bao gồm | Release policy |
|---|---|---|
| P0 | Auth/JWT/RBAC, ownership, facility/court, hours, blackout, search, availability, booking/cancel/history, idempotency, dashboard, UI, CI/test/deploy | Bắt buộc |
| P1 | Email sau commit; Redis cache-aside + benchmark | Chỉ khi P0 lõi qua gate, không chặn release |
| P2 | Kafka + transactional outbox + consumer notification | Chỉ sau MVP ổn định |

Out of scope: payment gateway/refund, đặt lặp, giá cao điểm, review/rating, bản đồ/bán kính, admin, microservices, chat, AI recommendation, loyalty, giữ chỗ tạm thời, giờ mở xuyên đêm, nhiều khoảng mở trong một ngày, xóa vật lý booking lịch sử. Thanh toán tại sân theo S2; không triển khai trạng thái thanh toán, hóa đơn hoặc nút thanh toán giả. Không tự thêm OAuth, WebSocket, Redis lock, Kubernetes hoặc hệ thống queue ngoài scope.

## 3. User journeys

### 3.1 Customer — từ tìm sân đến hủy

1. Truy cập trang tìm kiếm → lọc môn thể thao, khu vực, tên sân; xem danh sách đang hoạt động.
2. Mở court detail → chọn ngày địa phương của facility → xem các khoảng 60 phút còn trống.
3. Chọn 1–4 khoảng liên tiếp → xem giờ bắt đầu/kết thúc, timezone và tổng giá dự kiến.
4. Nếu chưa login, đăng nhập/đăng ký CUSTOMER → quay lại luồng đặt (giữ lựa chọn nếu còn hợp lệ).
5. Xác nhận đặt → gửi `POST /api/v1/bookings` kèm `Idempotency-Key` → server xác thực lại mọi điều kiện và commit.
6. Thành công: hiển thị booking ID, sân, giờ, giá snapshot, CONFIRMED; có link lịch sử. Conflict: thông báo dễ hiểu, refresh availability, chọn giờ khác; không hiển thị xác nhận giả.
7. Mở lịch sử/chi tiết → hủy nếu còn ít nhất 12 giờ → status CANCELLED, giữ lịch sử, giờ trống nếu không có ràng buộc khác.

### 3.2 Owner — thiết lập lịch và quản lý booking

1. Login OWNER → danh sách cơ sở của mình (kể cả INACTIVE khi quản trị).
2. Tạo facility, timezone, area → tạo court, number, môn, giá/giờ.
3. Thiết lập giờ mở/đóng cho từng ngày trong tuần; ngày nghỉ không có dòng giờ.
4. Tạo blackout bảo trì → không được overlap với booking CONFIRMED hoặc blackout hiện có theo BR-07; có thể xóa blackout của mình.
5. Xem booking theo cơ sở/sân/khoảng ngày, trạng thái; dashboard tổng hợp trong phạm vi owner.
6. Sửa giờ hoặc deactivate → hệ thống từ chối nếu phá invariant booking; lịch sử không bị xóa.

### 3.3 Failure journeys

- Hai khách chọn cùng giờ: cả hai có thể thấy availability trống; tại thời điểm commit chỉ một booking thành công. Người thua nhận 409.
- Mất HTTP response sau commit: client retry cùng key/payload, server trả booking cũ (200), không tạo mới.
- Token thiếu/hết hạn: protected API trả 401; UI yêu cầu login lại. Sai quyền: 403, không hiển thị dữ liệu không thuộc quyền.
- Redis/email lỗi (P1): booking vẫn đúng; không biến lỗi dịch vụ phụ thành lý do rollback booking đã commit.

## 4. Business rules (BR)

Nguồn S1 §2, §4–7. BR được thực thi ở backend, không chỉ validate frontend. Dùng `Clock` có thể inject để test boundary.

| ID | MUST | Vi phạm / kết quả |
|---|---|---|
| BR-01 | startsAt >= now + 60 phút và <= now + 30 × 24h (D1, horizon đề xuất); booking trong tương lai | 422 |
| BR-02 | Duration elapsed 1–4 giờ nguyên; start thuộc lưới 60 phút tính từ instant mở cửa (D2); end = start + duration | 422 |
| BR-03 | Cùng ngày địa phương, nằm trọn giờ mở cửa, facility và court đều ACTIVE, không đặt quá khứ/ngày nghỉ | 422 thời gian; 409 inactive |
| BR-04 | Không overlap booking CONFIRMED hay blackout cùng court; hai khoảng chạm biên hợp lệ | 409 |
| BR-05 | CUSTOMER chỉ hủy booking của mình khi start - now >= 12h; đúng 12h hợp lệ | 409 nếu muộn; 403 nếu không sở hữu |
| BR-06 | Hủy lại CANCELLED trả 200, không đổi cancelled_at và không xóa record | 200 |
| BR-07 | OWNER tạo blackout không overlap CONFIRMED; không overlap blackout khác theo mặc định đề xuất của S1 | 409 |
| BR-08 | Không sửa giờ hoạt động nếu làm booking CONFIRMED tương lai không còn hợp lệ | 409 |
| BR-09 | Chỉ deactivate facility/court khi không còn CONFIRMED chưa kết thúc (ends_at > now); giữ lịch sử | 409 |

### 4.1 Invariants bổ sung từ thiết kế dữ liệu S1

- Tất cả booking/blackout dùng khoảng nửa mở `[start,end)` với `end > start`. Hai khoảng overlap khi `a.start < b.end AND a.end > b.start`.
- Một booking thuộc một court và một customer; một customer có thể có nhiều booking. CANCELLED không chiếm availability, không được chuyển lại CONFIRMED; đặt lại là booking mới với key mới.
- `totalPrice = pricePerHour × elapsedHours`; tính bằng BigDecimal/NUMERIC, snapshot khi tạo, không nhận giá từ client. Giá sân thay đổi không làm đổi booking cũ. Tiền tệ chưa được quy định (D8).
- Không đổi timezone facility sau khi có bất kỳ booking/blackout theo S1. Không xóa vật lý facility/court có lịch sử, không cascade delete lịch sử.
- `facility_hours`: ISO weekday 1–7, một dòng mỗi ngày; không có dòng = ngày nghỉ; opens_at < closes_at; timezone IANA, default Australia/Sydney (D3).
- Thời gian booking lưu dưới dạng instant/TIMESTAMPTZ, UI hiển thị theo timezone của facility, không theo timezone máy client một cách ngầm định.

Ví dụ: court A có booking 10:00–12:00. Booking 11:00–13:00 phải bị từ chối; 12:00–13:00 được phép nếu các điều kiện khác đúng; court B có thể đặt 10:00–12:00. Sau khi hủy hợp lệ, khoảng cũ có thể được đặt lại với booking ID mới.

## 5. Functional requirements & acceptance criteria

Các FR ID là mã truy vết do PRD bổ sung, không thay thế Task ID của kế hoạch. Mọi FR dưới đây đều P0 trừ khi ghi khác. Given/When/Then rút gọn thành điều kiện → hành động → kết quả.

### FR-01 — Authentication và authorization

- Register(email, password, role); normalize email trim + lowercase, hash mật khẩu BCrypt/Argon2. Login cấp access JWT; `/auth/me` trả identity/role. Không serialize password_hash; lỗi login không lộ thông tin nhạy cảm.
- Protected API kiểm tra token, role, ownership tại backend; không chỉ hide button. Không cho mass assignment role/owner_id/customer_id qua resource DTO.
- AC-01a: email `Demo@example.com` rồi ` demo@example.com ` → một tài khoản, request trùng 409, kể cả đồng thời.
- AC-01b: thiếu/expired/invalid JWT → 401; CUSTOMER truy cập Owner API → 403; OWNER A chỉnh tài nguyên OWNER B → 403 và DB không đổi.
- AC-01c: sai password → 401; user response không chứa passwordHash. Register/login có validation.

### FR-02 — Facility management

- OWNER tạo, xem danh sách, sửa name/address/area/timezone và đổi status cơ sở của mình. owner_id từ JWT. Public chỉ đọc ACTIVE; owner quản trị được INACTIVE.
- AC-02a: tạo với dữ liệu hợp lệ → 201, owner đúng, không thể gán owner khác; invalid timezone → 422.
- AC-02b: owner khác sửa → 403; đổi timezone khi đã có booking/blackout bị từ chối (mã lỗi chờ D8); deactivate khi còn booking chưa kết thúc → 409; lịch sử giữ nguyên.

### FR-03 — Court management

- OWNER tạo court trong facility sở hữu; name, number dương, sportType chuẩn hóa, pricePerHour >= 0, status. Sửa thông tin và status; unique (facility_id, number).
- AC-03a: number trùng cùng facility → 409, khác facility được phép; giá âm → 422; không nhận facility/owner mới qua patch ngoài contract.
- AC-03b: đổi giá không đổi totalPrice cũ; inactive không xuất hiện public; không deactivate khi có CONFIRMED chưa kết thúc.

### FR-04 — Weekly operating hours

- PUT hours thay thế lịch tuần atomically; validate toàn bộ trước khi ghi. Không qua đêm, không trùng weekday. Đọc lịch công khai của facility ACTIVE.
- AC-04a: Mon 08:00–20:00 hợp lệ; Mon 20:00–08:00 hoặc weekday trùng → 422, không ghi một phần.
- AC-04b: thay giờ khiến một booking tương lai nằm ngoài giờ hoặc sai lưới → 409, kiểm tra toàn bộ court trong facility. Cùng lock protocol với booking.
- AC-04c: ngày không có dòng hours → availability rỗng.

### FR-05 — Court blackout

- OWNER tạo khoảng khóa có reason, xem danh sách và xóa theo court sở hữu; validate offset, end > start, ownership và overlap. Không có trạng thái BLOCKED slot cố định.
- AC-05a: blackout hợp lệ xuất hiện trong lịch và loại các khoảng giao nhau khỏi availability.
- AC-05b: overlap CONFIRMED/blackout → 409; blackout chạm biên không overlap; xóa đúng quyền → 204 và giải phóng giờ nếu các điều kiện khác đúng.
- AC-05c: book vs blackout đồng thời → không thể có cả hai bản ghi conflict cùng commit.

### FR-06 — Search và court detail

- Public tìm theo sportType, area (qua facility), name; danh sách phân trang, sort whitelist; hiển thị court name/number, sport, facility, địa chỉ, area, giá/giờ và timezone. Không có tìm bán kính/bản đồ.
- AC-06a: filter đúng, kết hợp điều kiện, kết quả không chứa facility/court inactive. Không có kết quả → empty state, không phải lỗi.
- AC-06b: page/size/sort hoặc filter format không hợp lệ → 400; detail ID không tồn tại/inactive với public → 404 (inactive 404 là [ĐỀ XUẤT] phù hợp public-only).
- [ĐỀ XUẤT] Search chưa lọc trực tiếp theo availability ngày; chọn ngày tại court detail. S1 chỉ quy định filter môn/khu vực/tên; mở rộng date filter cần review.

### FR-07 — Dynamic availability

- Public chọn court và ngày theo timezone facility; tính các khoảng 60 phút còn trống từ hours trừ blackout và CONFIRMED; áp dụng lead time/horizon. Client ghép 1–4 khoảng liên tiếp; không lưu `court_slots`.
- AC-07a: giờ mở 08–12, booking 09–10 và blackout 10–11 → trả 08–09, 11–12 nếu đủ lead time/horizon.
- AC-07b: CANCELLED không chiếm; interval chạm biên không overlap; ngày nghỉ trả danh sách rỗng. DST test tại §10 phải đạt.
- AC-07c: kết quả chỉ mang tính tham khảo, không reserve; POST booking luôn kiểm tra lại.
- Lưu ý nguồn: S1 §7 cho inactive → danh sách rỗng, §8 public chỉ trả ACTIVE. PRD đề xuất availability của ID inactive trả 200 danh sách rỗng; detail/list public vẫn không công bố inactive. Cần review D8 để thống nhất.

### FR-08 — Create booking

- CUSTOMER gửi courtId, startsAt, endsAt và Idempotency-Key bắt buộc; validate BR, tính totalPrice backend, commit booking CONFIRMED và idempotency record. Trả 201 lần đầu, 200 replay theo FR-11.
- AC-08a: khoảng hợp lệ → 201, đúng customerId/courtId, thời gian/giá snapshot, status CONFIRMED, cancelledAt null.
- AC-08b: thiếu key/format sai → 400; sai rule thời gian → 422; inactive/overlap → 409; unknown court → 404; không tạo row lỗi.
- AC-08c: 20 requests đồng thời dùng key khác nhau, cùng court và khoảng → đúng 1 booking CONFIRMED, 1 response 201 và 19 response 409 trong test kiểm soát (không timeout).

### FR-09 — Booking history và detail

- CUSTOMER xem tất cả booking của mình bao gồm CONFIRMED/CANCELLED, lọc status, phân trang; detail trả giá snapshot và thời gian; owner xem qua owner endpoints, không qua customer history.
- AC-09a: CUSTOMER A không thấy booking của B trong list; GET detail booking B → 403. Không lộ email hoặc dữ liệu cá nhân không cần thiết.
- AC-09b: hủy vẫn thấy lịch sử; sửa tên/giá sân không đổi giá đã chốt. Không phát sinh trạng thái COMPLETED; quá khứ có thể vẫn CONFIRMED theo baseline.

### FR-10 — Cancel booking

- CUSTOMER sở hữu booking hủy theo BR-05/06; transaction theo lock protocol. Đặt status CANCELLED và cancelled_at lần đầu, giữ total_price và lịch sử.
- AC-10a: tại đúng 12 giờ trước start → 200; tại 11h59m59s → 409; hủy lại sau lần đầu → 200 giữ cancelled_at, kể cả không còn đủ 12h.
- AC-10b: hủy A hợp lệ rồi đặt lại cùng khoảng bằng key mới → B CONFIRMED, A CANCELLED, cả hai record tồn tại.

### FR-11 — Idempotency

- Key scoped theo user cho POST bookings; hash canonical courtId + start/end instant (SHA-256 hex). Claim và booking cùng transaction, replay trạng thái hiện tại; không có FAILED/cleanup trong MVP.
- AC-11a: same key + same normalized payload (offset khác nhưng cùng instant) → 200 cùng ID sau lần đầu 201, một booking.
- AC-11b: same key + different hash → 409 IDEMPOTENCY_KEY_REUSED, booking cũ không đổi; user khác dùng cùng key không va chạm namespace.
- AC-11c: concurrent same key → 1 lần tạo, còn lại replay; rollback không có claim mồ côi; retry sau commit nhưng mất response → cùng ID; retry sau cancel → booking cũ CANCELLED.

### FR-12 — Owner dashboard

- OWNER xem booking của các facility sở hữu, lọc theo facility/court/khoảng ngày/status; tổng hợp booking theo sân/ngày. Không đưa booking owner khác vào cả list lẫn aggregate.
- AC-12a: owner A có 2 booking và owner B có 3 → dashboard A chỉ tính 2 trong cùng bộ lọc. Không chấp nhận ID facility/court khác quyền.
- AC-12b: empty range trả số 0/danh sách rỗng, không lỗi. **[ĐỀ XUẤT]** summary gồm totalBookings, confirmedBookings, cancelledBookings và breakdown theo sân/ngày; không có doanh thu thanh toán vì không có payment. Quy tắc ngày D8.

### FR-13 — Redis cache (P1)

- Cache-aside cho GET `/api/v1/courts/{courtId}`; key `courts:detail:{id}`, TTL ban đầu 10 phút, DTO public; miss đọc DB + set TTL; invalidation sau commit của thay đổi ảnh hưởng DTO (court/facility, kể cả status). Kiểm tra ACTIVE/visibility đúng kể cả cache stale; không dùng cache để cấp quyền hay quyết định booking.
- AC-13a: GET lần 1 miss, GET sau hit; giá/name thay đổi commit → đọc mới; rollback không công bố dữ liệu chưa commit.
- AC-13b: Redis down → fallback DB, log cảnh báo, booking vẫn chạy; cache invalidation lỗi không được làm lộ tài nguyên inactive; **[ĐỀ XUẤT]** kiểm tra visibility từ DB trước khi trả cache hoặc bypass cache nếu không thể bảo đảm visibility.
- AC-13c: báo cáo k6/Micrometer trước/sau theo workload giống nhau: p95, throughput, DB query count, hit/miss, error rate. TTL không thay thế quy tắc correctness; race cache fill vs invalidation ghi nhận trong limitation/test.

### FR-14 — Email notification (P1)

- Gửi email xác nhận/hủy sau commit; có thể dùng PostgreSQL notification_jobs + worker/Spring Scheduler theo S2. Không rollback booking nếu provider lỗi. Không gửi email khi transaction rollback hoặc replay không tạo transition mới.
- AC-14a: booking commit → job xử lý; provider fail → retry có giới hạn, ghi nhận lỗi; booking không đổi.
- AC-14b: hủy lặp/replay không sinh notification mới; rollback không gửi email. **[ĐỀ XUẤT]** tạo job trong cùng transaction nghiệp vụ để tránh mất event giữa commit và enqueue; worker chỉ đọc job đã commit. Chính sách retry cần review P1.

### FR-15 — Kafka notification (P2)

- Chỉ sau P0 ổn định. Transactional outbox ghi cùng transaction booking; publisher gửi `BookingCreated`/`BookingCancelled` vào `booking.events`, key bookingId. Consumer idempotent theo eventId; retry giới hạn/DLT; không claim exactly-once end-to-end với provider email.
- Event tối thiểu: eventId, eventType, bookingId, customerId, courtId, startsAt, occurredAt, version. Không có token/password hoặc PII không cần thiết.
- AC-15a: rollback → không event; broker outage → outbox vẫn pending, publisher retry; duplicate delivery → không nhân đôi tác vụ logic; ghi rõ limitation external email nếu crash giữa send và acknowledge.

## 6. UI/UX requirements

Nguồn quy định React/TS/Tailwind, customer và owner UI; không có wireframe/design system. Bảng sau là **[ĐỀ XUẤT]** về routes, layout và component behavior, không phải yêu cầu nguyên văn mentor.

| Screen / route đề xuất | Access | Thành phần chính | States bắt buộc |
|---|---|---|---|
| `/` hoặc `/courts` | Public | Search form, filter sport/area/name, court cards, pagination | loading, empty, error, results |
| `/courts/:courtId` | Public | Court/facility info, date picker, availability grid, price summary | loading, closed/empty, unavailable, selected, conflict |
| `/login`, `/register` | Public | Form, validation, role khi register | submitting, invalid, auth error |
| `/bookings/:bookingId` | Customer own | Booking confirmation/detail, status, cancel action | confirmed, cancelled, error, cancel pending |
| `/bookings` | Customer | History, status filter, pagination | loading, empty, error |
| `/owner` | Owner | Summary, facility/court/date filters, booking list link | loading, empty, error |
| `/owner/facilities` | Owner | List và form tạo/sửa/status | active/inactive, validation, conflict |
| `/owner/facilities/:id` | Owner own | Courts + hours editor + status | invalid, unsaved, saving, conflict |
| `/owner/courts/:courtId` | Owner own | Court editor, blackout list/create/delete | validation, conflict, empty |
| `/owner/bookings` | Owner | Booking table/filter/pagination | empty, loading, error |

UX acceptance: responsive desktop/mobile, label rõ ràng, keyboard navigation, focus visible, status không chỉ dựa vào màu. Hiển thị timezone và offset khi giờ lặp DST. Nút booking disable trong khi request đang gửi nhưng không thay idempotency backend. Cùng ý định retry giữ key/payload; chỉnh ý định chọn giờ mới sinh key mới. Sau 409 refresh giờ trống, không tự chọn giờ khác hoặc tự retry bằng key mới. Khi login hết hạn, không tự tạo booking ngoài ý định người dùng. Cancel có confirmation và giải thích 12h, không hiển thị thành công trước server response. Không dùng dữ liệu mock trong production/demo flow; seed hợp lệ được phép. **[ĐỀ XUẤT]** giao diện tối giản, nền trung tính, accent xanh teal, layout customer dạng card + time grid, owner dạng table/sidebar; không yêu cầu pixel-perfect. Language/currency ở D8.

## 7. Technical architecture

### 7.1 Stack (S1 §6; S2 §3)

| Layer | Stack | Constraint |
|---|---|---|
| Frontend | React, TypeScript, Tailwind | REST, typed DTO, customer/owner UI |
| Backend | Java 21, Spring Boot, Spring Security JWT | Modular monolith, REST, service transaction |
| Database | PostgreSQL, Flyway | Source of truth, constraints, transaction |
| Cache | Redis / Spring Data Redis | P1, cache-aside only |
| Async | DB worker (P1), Spring Kafka + Kafka (P2) | Post-commit notification only |
| Tests | JUnit 5, Testcontainers PostgreSQL, Playwright | Unit + real integration + E2E |
| Metrics | Micrometer, k6 | Benchmark P1 / diagnostics |
| DevOps | Docker Compose, GitHub Actions | Local repeatable, CI, cloud demo |

Không tự chọn phiên bản Spring Boot/Node/PostgreSQL cụ thể khi chưa xem repo. Chọn compatible stable versions tại task foundation, pin versions, ghi ADR. Kiểm tra cloud PostgreSQL có hỗ trợ `btree_gist` trước chọn hosting.

```mermaid
flowchart LR
  UI[React / TypeScript] -->|REST / JWT| API[Spring Boot modular monolith]
  API -->|Transactions and constraints| DB[(PostgreSQL)]
  API -. P1 cache-aside .-> R[(Redis)]
  DB -. P1 committed jobs .-> W[Email worker]
  DB -. P2 outbox .-> P[Publisher]
  P -.-> K[Kafka]
  K -.-> C[Notification consumer]
```

Modules: `auth`, `facility`, `court`, `schedule`, `booking`, `search`, `dashboard`; `cache`, `notification` sau lõi. HTTP controller → application/service → repository → database. DTO boundary không expose JPA entity thẳng. Giữ transaction boundary tại service; tránh gọi external provider trong transaction. Không tách microservices.

**[ĐỀ XUẤT]** Nếu repo mới, tổ chức theo feature/module; giữ repo hiện có nếu đã có cấu trúc tốt. Tối thiểu `backend/`, `frontend/`, `docs/`, `docker-compose.yml`, `.github/workflows/`, `.env.example`, `README.md`; Flyway migrations dưới backend resources. Không tạo module rỗng hoặc code P1/P2 chỉ để đủ folder.

## 8. Database requirements (DR)

Nguồn S1 §3–6. 7 bảng P0. PK UUID, FK bắt buộc NOT NULL trừ trường được đánh dấu nullable, RESTRICT/NO ACTION, timestamps TIMESTAMPTZ, monetary NUMERIC(12,2). Dùng PostgreSQL enum hoặc VARCHAR + CHECK nhất quán. snake_case database, camelCase Java/JSON. Không tạo `court_slots`.

```mermaid
erDiagram
  USERS ||--o{ FACILITIES : owns
  USERS ||--o{ BOOKINGS : places
  USERS ||--o{ IDEMPOTENCY_REQUESTS : sends
  FACILITIES ||--o{ COURTS : contains
  FACILITIES ||--o{ FACILITY_HOURS : defines
  COURTS ||--o{ COURT_BLACKOUTS : blocks
  COURTS ||--o{ BOOKINGS : receives
  BOOKINGS o|--o| IDEMPOTENCY_REQUESTS : links
```

ERD S1 trang 3: facility có tối đa 7 dòng hours, booking_id nullable + unique tạo quan hệ optional 1:1 với idempotency record. Mermaid chỉ thể hiện cardinality cơ bản, giới hạn 7 do weekday/check/unique đảm bảo.

| DR | Table | Fields và constraints (NN mặc định, trừ nullable) |
|---|---|---|
| DR-01 | `users` | id UUID PK; email VARCHAR(255) UQ, trim/lower CHECK; password_hash VARCHAR(255); role CUSTOMER/OWNER; created_at, updated_at TIMESTAMPTZ |
| DR-02 | `facilities` | id PK; owner_id FK users; name/address VARCHAR(255); area VARCHAR(100); timezone VARCHAR(64) IANA; status ACTIVE/INACTIVE; created_at, updated_at |
| DR-03 | `facility_hours` | id PK; facility_id FK; day_of_week SMALLINT CHECK 1–7; opens_at/closes_at TIME CHECK opens_at < closes_at; UQ(facility_id, day_of_week) |
| DR-04 | `courts` | id PK; facility_id FK; name VARCHAR(255); number INTEGER CHECK > 0; sport_type VARCHAR(50); status ACTIVE/INACTIVE; price_per_hour NUMERIC(12,2) CHECK >= 0; created_at, updated_at; UQ(facility_id, number) |
| DR-05 | `court_blackouts` | id PK; court_id FK; starts_at/ends_at TIMESTAMPTZ CHECK ends_at > starts_at; reason VARCHAR(255); created_at |
| DR-06 | `bookings` | id PK; customer_id FK users **không UQ**; court_id FK; starts_at/ends_at CHECK ends_at > starts_at; status CONFIRMED/CANCELLED; total_price NUMERIC(12,2) CHECK >= 0; created_at; cancelled_at nullable; status/cancelled_at CHECK; exclusion constraint |
| DR-07 | `idempotency_requests` | id PK; user_id FK; request_key VARCHAR(255); request_hash VARCHAR(64) SHA-256 hex; booking_id nullable FK bookings UQ; status PROCESSING/COMPLETED; created_at; UQ(user_id, request_key); status/booking_id CHECK |

### 8.1 Critical database invariant

Migration phải có constraint theo thiết kế S1 (không chỉ check application):

```sql
CREATE EXTENSION IF NOT EXISTS btree_gist;
ALTER TABLE bookings ADD CONSTRAINT ex_booking_overlap
  EXCLUDE USING gist (
    court_id WITH =,
    tstzrange(starts_at, ends_at, '[)') WITH &&
  ) WHERE (status = 'CONFIRMED');
```

- `tstzrange` (không dùng `tsrange`); `[)` cho phép back-to-back. SQLSTATE 23P01 → rollback và 409 BOOKING_OVERLAP; 23505 xử lý theo constraint cụ thể (email, court number, idempotency...). Không tiếp tục dùng transaction đã abort.
- CHECK booking: CONFIRMED ↔ cancelled_at IS NULL; CANCELLED ↔ cancelled_at IS NOT NULL. CHECK idempotency: PROCESSING ↔ booking_id IS NULL; COMPLETED ↔ booking_id IS NOT NULL.
- Index FK và các truy vấn court/time, customer/history, owner scope. **[ĐỀ XUẤT]** bắt đầu với index owner_id, facility_id, court_id, customer_id + starts_at phù hợp query thực tế; kiểm tra EXPLAIN trước thêm index trùng.
- Migration order: users → facilities → facility_hours/courts → court_blackouts/bookings → idempotency_requests, extension trước exclusion. Flyway versioned, không dùng Hibernate ddl-auto update để quản lý schema production. Test migration trên PostgreSQL sạch và direct constraint violations. Không sửa migration đã apply; thêm migration mới khi thay đổi.

P1 notification_jobs và P2 outbox_events chỉ thêm khi triển khai tương ứng (xem S2 §5/7). Không thêm vào migration P0.

## 9. Transaction, locking & idempotency design

### 9.1 Lock protocol (S1 §6)

Mọi write path ảnh hưởng lịch (`book`, `cancel`, `create/delete blackout`, `update hours`, `deactivate`, thay đổi status) MUST dùng chung thứ tự: facility → court (nhiều sân thì theo ID ổn định). Dùng pessimistic row lock (`SELECT ... FOR UPDATE` hoặc JPA tương đương). Sau lock đọc lại dữ liệu cần validate, không dùng snapshot/entity cache cũ. Facility lock tuần tự hóa các booking cùng facility; chấp nhận MVP, đo trước tối ưu.

Exclusion constraint bảo vệ booking–booking; không bảo vệ trực tiếp booking–blackout hoặc booking–hours ở bảng khác. Protocol lock + recheck mới bảo vệ cross-table invariants. **[ĐỀ XUẤT]** cập nhật giá/timezone và các write ảnh hưởng booking validation cũng tuân thủ cùng lock order để snapshot giá/trạng thái nhất quán. Owner update hours kiểm tra tất cả court liên quan, kể cả booking đang diễn ra chưa kết thúc nếu giờ mới làm mất tính hợp lệ (mặc định an toàn, cần review BR-08 vì wording S1 §2 là tương lai).

### 9.2 Booking transaction algorithm (không phải code hoàn chỉnh)

```text
Authenticate CUSTOMER; validate syntax and required key; normalize payload
BEGIN READ COMMITTED
  Claim (userId, requestKey) with INSERT ... ON CONFLICT DO NOTHING
  If already claimed:
    Read committed record after competing transaction completes
    Different requestHash -> conflict 409
    COMPLETED and same hash -> read current booking, return replay 200
  Else:
    Lock facility then court; reload authoritative values
    Validate BR, ownership where applicable, overlap, and current price
    Insert CONFIRMED booking (DB exclusion is final guard)
    Update idempotency record to COMPLETED + bookingId
COMMIT
Return 201 (or 200 replay)
On failure: rollback whole transaction; map error outside aborted transaction
```

Use claim before facility/court lock; no committed PROCESSING expected in P0. Do not catch constraint failure and continue inside transaction. If competing insert waits then first transaction rolls back, second can claim and execute. Client retry on transient failure with original key. Canonical hash must normalize UUID and instant representations; deterministic serialization (not raw JSON string). Same-key replay bypasses business time/availability checks for new booking but not authentication/format/hash checks. Do not delete key automatically in MVP. P1 notification only for newly committed transitions, not replay.

### 9.3 Booking state machine

```mermaid
stateDiagram-v2
  [*] --> CONFIRMED : create committed
  CONFIRMED --> CANCELLED : cancel allowed
  CANCELLED --> CANCELLED : repeated cancel / no mutation
```

No PENDING, COMPLETED, EXPIRED or PAYMENT states. A past CONFIRMED booking is history; it does not become a separate status automatically. A cancellation cannot be undone; rebooking is new identity.

## 10. Availability and timezone design

Inputs: courtId, date LocalDate in facility timezone. Load court/facility + hours. If inactive or closed → empty (see D8). Resolve date + opens_at/closes_at using IANA ZoneRules; do not add local hours to midnight epoch. If boundary local time nonexistent or ambiguous → 422 per S1 proposed policy, no silent shift. Convert to Instant, query overlapping CONFIRMED and blackouts, derive 60-minute elapsed grid from opening instant; include only full blocks within hours and not intersecting blocked intervals. Apply lead time and horizon; for a multi-hour selection validate final interval on booking. Return ISO 8601 timestamps with offset and timezone. Clock injected for deterministic tests.

DST regression from S1: Sydney 04/04/2027, opening 10:00–12:00 → 10:00+10:00 (00:00Z) and 11:00+10:00. Midnight + 10 elapsed hours would incorrectly yield 09:00 local. Repeated 02:30 offset disambiguates within a valid open interval; ambiguous/nonexistent opening or closing boundary returns 422. Reject client timestamp with no offset. Tests must set Clock near date, within horizon, not rely on system time. For a partial final 60-minute block, omit it.

**[ĐỀ XUẤT]** D1 horizon checks booking start inclusive (`start <= now+30d`); all chosen blocks must remain within valid grid and hours. S1 does not explicitly specify whether booking end must also lie within horizon; confirm D8 and use the same rule for availability and booking before coding. If using start-only horizon, UI must not incorrectly hide a valid multi-hour selection merely because later constituent block starts beyond horizon; contract needs explicit handling. Do not silently implement inconsistent policy.

## 11. API contract

Base URL `/api/v1`. JSON camelCase; IDs UUID; date `YYYY-MM-DD` theo facility timezone; booking timestamps ISO 8601 có offset hoặc Z. Bearer JWT cho protected endpoints. Các endpoint và status chính lấy từ S1 §8–9. `Own` = ownership backend. 401 mọi protected endpoint khi token thiếu/invalid/expired; 403 sai role/ownership; 400 format/syntax; 404 resource không tồn tại; 409 state conflict; 422 business validation.

### 11.1 Endpoint inventory

| Method | Path (sau /api/v1) | Access | Success | Errors chính (ngoài 500/503) |
|---|---|---|---|---|
| POST | `/auth/register` | PUBLIC | 201 | 400,409,422 |
| POST | `/auth/login` | PUBLIC | 200 | 400,401 |
| GET | `/auth/me` | AUTH | 200 | 401 |
| POST | `/facilities` | OWNER | 201 | 400,401,403,422 |
| GET | `/facilities` | PUBLIC | 200 | 400 |
| GET | `/facilities/{facilityId}` | PUBLIC | 200 | 404 |
| GET | `/owner/facilities` | OWNER | 200 | 401,403 |
| PATCH | `/facilities/{facilityId}` | OWNER Own | 200 | 400,401,403,404,422 |
| PATCH | `/facilities/{facilityId}/status` | OWNER Own | 200 | 400,401,403,404,409 |
| POST | `/facilities/{facilityId}/courts` | OWNER Own | 201 | 400,401,403,404,409,422 |
| GET | `/facilities/{facilityId}/courts` | PUBLIC | 200 | 404 |
| GET | `/courts/{courtId}` | PUBLIC | 200 | 404 |
| PATCH | `/courts/{courtId}` | OWNER Own | 200 | 400,401,403,404,409,422 |
| PATCH | `/courts/{courtId}/status` | OWNER Own | 200 | 400,401,403,404,409 |
| GET | `/facilities/{facilityId}/hours` | PUBLIC | 200 | 404 |
| PUT | `/facilities/{facilityId}/hours` | OWNER Own | 200 | 400,401,403,404,409,422 |
| POST | `/courts/{courtId}/blackouts` | OWNER Own | 201 | 400,401,403,404,409,422 |
| GET | `/courts/{courtId}/blackouts` | OWNER Own | 200 | 401,403,404 |
| DELETE | `/courts/{courtId}/blackouts/{blackoutId}` | OWNER Own | 204 | 401,403,404 |
| GET | `/courts` | PUBLIC | 200 | 400 |
| GET | `/courts/{courtId}/availability` | PUBLIC | 200 | 400,404,422 |
| POST | `/bookings` | CUSTOMER | 201/200 | 400,401,403,404,409,422 |
| GET | `/bookings` | CUSTOMER | 200 | 400,401,403 |
| GET | `/bookings/{bookingId}` | CUSTOMER Own | 200 | 401,403,404 |
| POST | `/bookings/{bookingId}/cancel` | CUSTOMER Own | 200 | 400,401,403,404,409 |
| GET | `/owner/bookings` | OWNER | 200 | 400,401,403 |
| GET | `/owner/dashboard/summary` | OWNER | 200 | 400,401,403 |

**Contract gap:** public reads không trả INACTIVE nhưng owner UI cần đọc chi tiết và danh sách sân INACTIVE của mình để quản trị/reactivate. S1 chưa định nghĩa đầy đủ owner reads. **[ĐỀ XUẤT]** bổ sung GET `/owner/facilities/{facilityId}`, `/owner/facilities/{facilityId}/courts`, `/owner/facilities/{facilityId}/hours`, `/owner/courts/{courtId}` với OWNER Own, 200/401/403/404. Không nới lỏng public endpoint để giải quyết vấn đề này. Chốt ở D8 trước owner UI; các endpoint đề xuất không phải endpoint đã duyệt của S1.

### 11.2 DTO contract đề xuất (review trước implementation)

S1 chưa cho toàn bộ JSON schema ngoài create booking. Các field bên dưới là **[ĐỀ XUẤT]** nhằm đồng bộ frontend/backend. Xây OpenAPI cùng task; không để agent tự đặt tên khác nhau giữa hai phía.

| Resource / action | Request fields | Response fields chính |
|---|---|---|
| Register | email, password, role | id, email, role (access token sau register hay login riêng: D8) |
| Login | email, password | accessToken, tokenType, expiresIn, user: id/email/role |
| Me | none | id, email, role |
| Facility create/patch | name, address, area, timezone (patch only allowlisted) | id, name, address, area, timezone, status, createdAt, updatedAt |
| Court create/patch | name, number, sportType, pricePerHour | id, facilityId, name, number, sportType, pricePerHour, status, facility summary, createdAt, updatedAt |
| Status | status: ACTIVE/INACTIVE | updated resource DTO |
| Hours PUT | hours: array of dayOfWeek, opensAt, closesAt | facilityId, timezone, hours |
| Blackout create | startsAt, endsAt, reason | id, courtId, startsAt, endsAt, reason, createdAt |
| Court search | sportType, area, name, page, size, sort (query) | paginated CourtSummary |
| Availability | date (query, required) | courtId, date, timezone, pricePerHour, slots: startsAt/endsAt |
| Booking create | courtId, startsAt, endsAt; Idempotency-Key header | id, courtId, startsAt, endsAt, status, totalPrice, timezone, createdAt, cancelledAt |
| History | status, page, size, sort | paginated BookingSummary |
| Cancel | no business body | BookingDetail updated/current |
| Owner bookings | facilityId, courtId, from, to, status, page, size | paginated BookingSummary, owner-scoped |
| Dashboard | facilityId, courtId, from, to | totalBookings, confirmedBookings, cancelledBookings, breakdown |

List envelope đề xuất: `items`, `page` (zero-based), `size`, `totalElements`, `totalPages`; default size 20, max 100; default sort ổn định có tie-breaker ID. Reject unknown sort fields. Text search case-insensitive; exact matching cho sportType/area chuẩn hóa hoặc rule được chốt ở D8. PATCH chỉ chấp nhận field allowlist, không update ownership; null handling phải rõ. Error body có code/message/fieldErrors (nếu có)/traceId; không lộ stacktrace/SQL/token.

### 11.3 Create booking — canonical contract

```http
POST /api/v1/bookings
Authorization: Bearer <access-token>
Idempotency-Key: 04e2ec84-9c1e-4b4c-9fc4-72a5fc9923a3
Content-Type: application/json
```

```json
{
  "courtId": "09a4cb5a-729f-4b15-98d8-16cc356e7694",
  "startsAt": "2027-04-04T10:00:00+10:00",
  "endsAt": "2027-04-04T12:00:00+10:00"
}
```

Illustrative response, 201 (200 replay; current booking state):

```json
{
  "id": "4385d9f0-d7f5-4614-b558-bfd264f5d314",
  "courtId": "09a4cb5a-729f-4b15-98d8-16cc356e7694",
  "startsAt": "2027-04-04T10:00:00+10:00",
  "endsAt": "2027-04-04T12:00:00+10:00",
  "timezone": "Australia/Sydney",
  "status": "CONFIRMED",
  "totalPrice": 80.00,
  "createdAt": "2027-04-03T00:00:00Z",
  "cancelledAt": null
}
```

Ví dụ date/ID/giá minh họa, không phải dữ liệu demo bắt buộc. Clock của test phải nằm trong horizon, không lấy ngày hôm nay một cách ngẫu nhiên. Backend tính giá giả định 40/giờ ở ví dụ này.

| Condition | HTTP | code (S1 §9) |
|---|---:|---|
| Missing key / invalid JSON, UUID, timestamp format | 400 | INVALID_REQUEST |
| Missing/invalid/expired token | 401 | UNAUTHENTICATED |
| Not CUSTOMER | 403 | FORBIDDEN |
| Court not found | 404 | COURT_NOT_FOUND |
| Court/facility inactive | 409 | COURT_UNAVAILABLE |
| Booking overlap, SQLSTATE 23P01 | 409 | BOOKING_OVERLAP |
| Blackout overlap | 409 | BLACKOUT_OVERLAP |
| Same key, different hash | 409 | IDEMPOTENCY_KEY_REUSED |
| Lead/horizon/duration/grid/hours violation | 422 | BOOKING_RULE_VIOLATION |
| Transient database/network unavailability | 503 | SERVICE_UNAVAILABLE [ĐỀ XUẤT code] |
| Unexpected failure | 500 | INTERNAL_ERROR [ĐỀ XUẤT code] |

```json
{
  "code": "BOOKING_OVERLAP",
  "message": "The selected time is no longer available.",
  "traceId": "example-trace-id"
}
```

**[ĐỀ XUẤT]** additional codes: EMAIL_ALREADY_EXISTS (409), COURT_NUMBER_EXISTS (409), CANCELLATION_WINDOW_CLOSED (409), SCHEDULE_CONFLICT (409), RESOURCE_NOT_FOUND (404), VALIDATION_ERROR (422). Finalize with OpenAPI; UI maps code instead of parsing message text. No mock success when backend fails.

## 12. Non-functional requirements (NFR)

| ID | Requirement | Verification |
|---|---|---|
| NFR-01 Security | JWT signature/expiry verification; hashed passwords; RBAC + ownership; parameterized queries; allowlisted DTO/sort; secrets via env; no sensitive log payloads | Security integration tests, config review |
| NFR-02 Consistency | Database truth; transactions all-or-nothing; lock protocol; no stale availability as authorization | PostgreSQL concurrency and rollback tests |
| NFR-03 Reliability | Predictable errors and retry behavior, no partial booking writes, P1 degradation isolated | Simulate failure, replay, outage |
| NFR-04 Maintainability | Modular monolith, DTOs, migration history, readable service boundaries, no needless abstractions | PR review, code and docs |
| NFR-05 Time correctness | IANA zone, offset timestamps, injected Clock, DST tests, local date filters | Boundary/DST integration tests |
| NFR-06 Performance | Measure before optimize; paginate lists, avoid obvious N+1; cache only P1; compare workload baseline | SQL metrics, k6 when P1 |
| NFR-07 Usability | Responsive UI, meaningful empty/error/loading states, keyboard usable, feedback after actual API result | Playwright/manual smoke |
| NFR-08 Observability | traceId on errors, structured logs, health and metrics as appropriate; redact secrets/passwords/tokens | Failure tests/log review |
| NFR-09 Portability | Docker Compose local; Flyway clean DB; reproducible config; CI build/test; cloud demo | New checkout setup + CI + smoke |

**[ĐỀ XUẤT]** security defaults for D8 review: HTTPS on deployed demo; CORS allowlist frontend origin; short-lived access JWT, no refresh token in P0 unless explicitly agreed; token storage strategy threat-modelled (in-memory preferred for simple P0; if cookie, review CSRF, HttpOnly, Secure and SameSite). Never use hardcoded JWT secrets, permissive CORS with credentials, plaintext passwords, or expose DB/Redis directly to public internet. Add login abuse/rate limit consideration before production; source is demo, not production-grade SLA. Restrict management endpoints and seed credentials. Exact token TTL/password policy, language, currency and deployment provider not given by sources.

## 13. Test strategy and acceptance matrix

JUnit 5 unit tests for rules; Spring integration with PostgreSQL Testcontainers (not H2 substitute for GiST/locking); Playwright customer/owner E2E; GitHub Actions on PR. Test data isolated and deterministic using injected Clock. Concurrency tests use independent transactions/connections, synchronized start barrier, sufficiently sized pool, count DB rows after all transactions complete. Verify HTTP response AND database invariant. Do not mark test passed without execution evidence.

| Test ID | Scenario | Expected | Trace |
|---|---|---|---|
| T01 | Register mixed-case and trimmed duplicate email, sequential/concurrent | One normalized email; 409 duplicate | FR-01, DR-01 |
| T02 | Missing, malformed, expired JWT; cross-role; cross-owner and cross-customer access | 401/403, no unauthorized mutation or leakage | FR-01–12 |
| T03 | Flyway from empty PostgreSQL; invalid FK/check/UQ/direct overlapping INSERT | Correct migrations/constraints; 23P01 for exclusion | DR-01–07 |
| T04 | Lead time 59m59s / exactly 60m; horizon exact / beyond | Reject/allow at boundary; 422 invalid | BR-01 |
| T05 | Duration 0/0.5/1/4/5h; off-grid; end before start; outside hours, day off | Only valid 1–4h aligned intervals accepted | BR-02/03 |
| T06 | Adjacent, partial overlap, containment, same time different courts | Adjacent/different court pass; overlap 409 | BR-04 |
| T07 | Price update after create; client attempts totalPrice injection | Historical snapshot unchanged; client cannot control price | FR-03/08 |
| T08 | Cancel at 12h, just under 12h, repeat, unauthorized | 200 / 409 / stable cancelledAt / 403 | BR-05/06 |
| T09 | Cancel then rebook new key | Two historical rows, only new CONFIRMED | FR-10/11 |
| T10 | Blackout overlap booking/blackout, adjacency, delete own vs foreign | 409 conflicts; 204 valid delete; ownership enforced | BR-07, FR-05 |
| T11 | Change hours removing booking or altering grid; deactivate with active/future booking | 409; hours/status unchanged | BR-08/09 |
| T12 | Availability subtract CONFIRMED/blackout; CANCELLED not blocking; closed/inactive | Correct grid and response policy | FR-07 |
| T13 | Sydney 04/04/2027 10–12 local | First 00:00Z; offset +10:00; no midnight addition error | FR-07, §10 |
| T14 | Ambiguous/nonexistent open/close; repeated inner hour; timestamps without offset | 422 boundary; distinguish repeated instants; 400 missing offset | §10 |
| T15 | 20 concurrent booking requests, separate keys, same interval | 1 × 201, 19 × 409, exactly 1 CONFIRMED | FR-08, DR-06 |
| T16 | Booking vs blackout concurrent | No overlapping records both committed | FR-05/08 |
| T17 | Booking vs hours update and deactivate concurrent | Serial valid outcome, no invariant violation | BR-08/09 |
| T18 | Sequential/concurrent same key and canonical payload | Single booking, 201 first, 200 replay | FR-11 |
| T19 | Same key/different hash; different user/same key | 409 reuse; user namespace isolated | FR-11 |
| T20 | Force failure after key claim/booking before commit | No orphan key/booking; retry may execute | FR-11 |
| T21 | Commit succeeds, response lost; retry after cancellation | Same ID, latest status, no new booking | FR-11 |
| T22 | Search filters/invalid pagination/sort; inactive exclusion | Correct results, 400 invalid, no leaks | FR-06 |
| T23 | Dashboard list/aggregate cross-owner, empty and date boundaries | Only own data, consistent counts | FR-12 |
| T24 | Customer E2E: search → date → book → history → cancel | UI and real DB reflect each action | FR-06–11 |
| T25 | Owner E2E: manage facility/court/hours/blackout → dashboard | UI and DB correct; errors surfaced | FR-02–05/12 |
| T26 | P1 Redis hit/miss/TTL/commit invalidation/outage | Correct DTO, DB fallback, no booking dependency | FR-13 |
| T27 | P1 mail success/failure/rollback/replay | Post-commit job, retry, no extra event on replay | FR-14 |
| T28 | P2 broker down/duplicate/rollback/retry/DLT | Atomic outbox, idempotent logical handling | FR-15 |
| T29 | Cloud smoke: public search + authenticated demo workflows | Live demo works, config/secrets safe | NFR-09 |

T01–T25, T29 are P0. T26–28 only if feature implemented. Detailed test IDs above are PRD additions; not the unavailable Excel test-case IDs. Do not equate acceptance criteria with actual test results. Include test report command, date, environment, commit, pass/fail, evidence, known limitations.

## 14. Implementation roadmap (8 weeks / 144h)

Preserve S1 §11 task groups and exit gates. Individual task descriptions below are **[ĐỀ XUẤT]** mappings, not the original Excel tasks; IDs D01–F05 are reused from S1 ranges only. If tracker becomes available, reconcile before treating exact ID-to-description mappings as canonical. Each week 18h; no start date assigned. One main task in progress at a time.

| Week | Source task range | PRD work breakdown (proposed sequence) | Exit gate |
|---|---|---|---|
| 1 | D01–D07 | D01 confirm BR and decisions; D02 ERD/DR; D03 API contract review; D04 repo/Compose; D05 Flyway constraints; D06 auth/register/login; D07 security/me + tests | BR/DR/API reviewed; clean migration; JWT/role verified |
| 2 | S01–S05 | S01 facility CRUD/status; S02 court CRUD/status; S03 hours; S04 blackout; S05 ownership/lock integration and schedule review | Owner backend CRUD + authorization + locks |
| 3 | B01–B06 | B01 time/grid utility; B02 availability; B03 booking transaction; B04 history/detail; B05 cancel; B06 business/DST tests | Booking/cancel/history work; time rules verified |
| 4 | I01–I05 | I01 idempotency claim/replay; I02 conflict/rollback; I03 concurrent booking; I04 cross-write races; I05 backend regression | PostgreSQL/Testcontainers core green |
| 5 | U01–U04 | U01 customer search/detail/auth; U02 booking/history/cancel UI; U03 owner management UI; U04 booking list/dashboard | Real full-stack customer and owner flow |
| 6 | Q01–Q05 | Q01 E2E; Q02 GitHub Actions; Q03 OpenAPI/error review; Q04 optional Redis + benchmark; Q05 optional email if capacity | CI green; P1 only after core gate |
| 7 | R01–R05 | R01 Docker/config production; R02 cloud deploy; R03 smoke/seed; R04 README/API/ERD; R05 deployment fixes | Demo URL + repeatable setup |
| 8 | F01–F05 | F01 regression; F02 review security/concurrency; F03 test report/benchmark if P1; F04 demo video + limitations; F05 buffer or Kafka P2 only if capacity | P0 DoD; evidence and handover |

Dependencies: D01–D03 review before D04/D05; schema and auth before resource writes; facility/court/hours/blackout before booking; booking + idempotency + real concurrency before exposing customer booking UI or deployment; backend gate week 4 before Redis. Week 3 booking logic is internal/testable; final public POST contract must not be released without idempotency. Week 6 P1 work conditional, not fixed obligation. If delayed, cut P2 then P1, not tests/security/deploy. Use weeks 7–8 buffer; do not expand scope mid-task.

### 14.1 Per-task execution protocol

Understand → Design → Implement → Run → Debug → Review → Improve.

Task must have: ID, dependencies, requirement IDs, expected behavior, acceptance tests, minimal file scope, implementation evidence, review status. Before changes: inspect current repo, conventions, existing tests; explain approach and trade-offs. During changes: small diffs; don't rewrite unrelated modules or add unapproved dependencies. After changes: run relevant tests/build, summarize exact commands/results, list files, outstanding issues, migration/config changes, and review questions. If blocked, log error/hypothesis/steps attempted, never fake tests. Do not advance to next task until current exit gate reviewed. A task written but not tested is not Done.

## 15. Definition of Done (DoD) and release

- [ ] All P0 FRs accepted, BR invariants tested, D1–D7 reviewed and D8 gaps resolved or explicitly deferred without compromising correctness.
- [ ] Flyway clean migration and direct constraints verified on real PostgreSQL; no `court_slots`.
- [ ] T15 concurrency evidence: 1 success, 19 conflict, 1 confirmed; cross-write race tests pass.
- [ ] Idempotency retry/rollback/replay tests pass; ownership and JWT security tests pass.
- [ ] Customer and Owner E2E pass against backend; no mock success/data leakage.
- [ ] CI green on PR, pinned dependencies/config documented, no secrets committed.
- [ ] Cloud demo URL works, smoke test passes, README English includes local setup and test commands.
- [ ] ERD, business rules, database/API/OpenAPI docs align with shipped implementation.
- [ ] Test report, video demo, known limitations and status of optional features included.
- [ ] If Redis shipped, benchmark before/after + invalidation/outage evidence; if notifications shipped, retry/duplicate behavior documented.

Handover: source repository, README, PRD/ERD/DR/BR/API, test report, live demo URL, video, benchmark only if Redis P1 implemented. Developer must explain why range `[)`; exclusion vs unique; facility/court lock; 23P01; idempotency transaction; DST; ownership. No item is checked as complete in this document.

## 16. Decisions, gaps and assumptions (review gate)

### 16.1 D1–D7 — proposed in baseline S1 §2, pending mentor confirmation

| ID | Default in this PRD (provisional) | Impact |
|---|---|---|
| D1 | 30 × 24h horizon from Instant.now; minimum 60m | Booking and availability boundary |
| D2 | 1–4 elapsed hours, grid every 60m from open | Range generation, price |
| D3 | IANA timezone default Sydney; no overnight; one range/day; absent row closed | Hours, DST |
| D4 | area on facility; court name+number, sport_type normalized VARCHAR | DB/search |
| D5 | Success-only idempotency; same transaction, replay 200 current state | API/transaction |
| D6 | 422 time rule; 409 conflicts; 403 wrong ownership; repeat cancel 200 | Error contract |
| D7 | Redis/email P1; Kafka P2; P0 must be independent, 144h budget | Scope/release |

### 16.2 D8 — contract gaps surfaced by PRD (not in source as D8)

These choices are not yet approved. Agent should propose/review during D01–D03 or relevant later task, not silently invent requirements. Defaults below enable discussion and planning; implementation of affected behavior waits for agreement. Unaffected foundation tasks may proceed after their own review.

| Ref | Gap / risk | Suggested decision |
|---|---|---|
| D8a | Currency and UI language not specified | Single currency AUD for Sydney demo; English UI and README, Vietnamese PRD. Confirm before pricing/UI |
| D8b | Start-only horizon vs end-inclusive, consistency of multi-block UI | Prefer requiring entire interval within horizon to simplify contiguous selection; this is a proposed clarification/change to BR-01, not confirmed. If start-only kept, design explicit valid-start/duration semantics. Review before B01 |
| D8c | Public ACTIVE only vs availability inactive empty; owner reads inactive | Public list/detail exclude inactive (404 detail); availability existing inactive → 200 empty per S1 §7, or consistently 404 if agreed. Add owner-scoped GET paths §11.1 |
| D8d | Auth register response, access TTL, password constraints/storage; role self-selection | Login returns access JWT, register returns user only; short-lived access token, re-login, no refresh P0; choose explicit TTL and secure storage. Owner self-signup for demo only |
| D8e | Owner summary dates/count and explicit foreign filters | Use start time in [from,to), local day in selected facility timezone; require facility when aggregating local dates or explicitly define cross-facility timezone. Count CONFIRMED + CANCELLED separately; reject foreign resource filters 403 |
| D8f | Hours edit: future only vs currently ongoing, grid changes | Protect all CONFIRMED not ended and ensure new schedule still contains/aligned; do not retroactively reinterpret historical bookings. Reject timezone changes after booking/blackout (propose 422 matching S1 patch contract) |
| D8g | Blackout range limit: future-only, hours alignment, max span | Allow arbitrary offset-aware positive interval (including outside opening hours) for maintenance, no booking overlap; no artificial duration grid. Agree future/past and delete policy before S04 |
| D8h | Sport type allowed values and normalization; area/name matching | Review small seed vocab (e.g. BADMINTON, TENNIS, FOOTBALL, BASKETBALL); normalized VARCHAR, not DB enum; simple case-insensitive name and explicit filter match semantics |
| D8i | Full JSON DTOs, pagination, PATCH semantics and validation status | Use §11.2 as draft; confirm OpenAPI before frontend. Align any 400/422 split consistently |
| D8j | Optional cache/email architecture failure modes | Review cache invalidation race and visibility; atomic job/outbox; bounded retry and email duplicate-delivery limitation; only when P1/P2 taken |
| D8k | Cloud provider, exact versions, budget, seed/demo accounts | Inspect existing repo; choose reproducible pinned compatible versions and provider supporting PostgreSQL btree_gist; use demo-only data and environment secrets |
| D8l | Booking display timezone/offset and precision | Use canonical instant with explicit offset, facility zone for display, exact duration/grid checks (no rounding to accept invalid request), test fractional seconds near boundaries |

## 17. Risk register

| Risk | Severity | Mitigation / gate |
|---|---|---|
| Agent follows obsolete PDF slot design | Critical | S1 precedence; forbidden `court_slots`; review schema before code |
| Booking vs blackout/hours/deactivate race | Critical | Same facility→court lock across all write paths, recheck after lock, T16–17 |
| Retry produces duplicate or orphan key | Critical | Atomic claim+booking, real concurrent tests and rollback |
| Broken ownership / IDOR | Critical | Backend scope predicates, role checks, negative tests on reads and mutations |
| DST or wrong timezone corrupts booking | Major | ZoneRules, Instant, offset input, Clock, T13–14 |
| Facility lock limits throughput | Major | Accept MVP trade-off; measure before changing protocol |
| Cached inactive/old price exposed | Major P1 | Post-commit invalidation, visibility check, fallback, report stale-data limitation |
| Agent invents features or tests | Major | Scope guardrail, task review, command evidence, no P1 until P0 gate |
| Deployment provider missing extension | Major | Verify btree_gist and migration early; choose compatible environment |
| 144h insufficient | Major | Prioritize backend invariant tests, E2E/CI/deploy; cut P1/P2; buffer weeks 7–8 |

## 18. Coding agent instructions — paste into agent chat or repository rules

The following is a starter prompt, not permission to implement the full product. Copy this section into your coding agent and attach this PRD. In a repo, keep `docs/PRD.md` as canonical product spec, update through reviewed changes.

```text
You are my senior software engineering pair programmer for CourtSlot.
Read docs/PRD.md (or CourtSlot_PRD.md attached) in full before changes.
Treat CourtSlot baseline v2.0 as authoritative; v1.1 is historical reference.

Goal: build the P0 MVP in small, reviewable, tested iterations.
Do not generate the whole application in one run. Do not implement P1/P2
until I explicitly approve after the P0 core gate.

Non-negotiable invariants:
- No court_slots table or fixed slotId booking model.
- One court per booking; dynamic range, [start,end), 1–4 elapsed hours.
- PostgreSQL is the source of truth; GiST tstzrange exclusion for CONFIRMED.
- Same facility -> court lock protocol for all schedule-affecting writes.
- Idempotency key claim and booking commit atomically; same key/hash replays
  current booking; different hash returns 409. No Redis booking lock.
- JWT + role + server-side ownership; never trust client ownerId, customerId,
  or totalPrice. Never leak secrets or password hashes.
- Use facility IANA timezone, offset-aware input, Instant and injected Clock.
- Preserve cancelled history. No fake success or mock backend in demo flow.

For each task:
1. Inspect the repository, existing code, migration history and tests first.
2. Cite the relevant BR/FR/DR/API/test IDs and verify dependencies.
3. Explain the problem, propose a minimal plan, list affected files,
   trade-offs and acceptance tests. Identify unresolved D1–D7/D8 decisions.
4. Ask me to explain or approve the approach before code. Default to mentor
   mode: let me implement the critical logic; provide hints/pseudocode.
   If I explicitly request implementation, write only the approved task.
5. Never silently alter the stack, schema, API or scope. Do not edit applied
   migrations, introduce unrelated packages, or delete user changes.
6. Run relevant unit/integration/E2E/build commands where available; for
   locking/exclusion use real PostgreSQL Testcontainers, not H2.
7. Report exactly what ran, pass/fail, evidence, risks, files changed and
   unresolved blockers. Never claim tests passed without execution.
8. Stop for review. Do not start the next task automatically.

Start with D01 (review decisions/business rules), not implementation.
If an existing repository already has completed work, audit it against
PRD and show evidence before marking any task Done. Do not reset or
rewrite the repository. Return a proposed next smallest task.
```

### First iteration deliverable (D01)

Without writing application code, produce a decision checklist D1–D7 and relevant D8a–D8l, list BR invariants and 5 edge cases to validate, identify ambiguities and options, propose decisions for my review. Exit gate: I can explain why fixed slots are not the chosen data model, how `[)` overlap works, and what should happen with cancellation, retry and conflicting owner edits. Then proceed to D02 ERD/DR review, not full implementation.

## 19. Source traceability index

| PRD section | Source |
|---|---|
| 0–3 Product, scope, users | S1 p1–2; S2 p1–2 (problem and on-site payment) |
| 4–5 BR / core FRs | S1 p2, p4–10; S2 p2 only compatible details |
| 6 UI | S1 p1, p7, p11–12; routes/layout are PRD proposals |
| 7 Architecture | S1 p7; S2 p3 |
| 8 ERD / DR | S1 p3–7 (ERD figure and data dictionary) |
| 9–10 Idempotency/concurrency/time | S1 p6–8 |
| 11 API | S1 p9–10; added DTOs/owner reads marked proposals |
| 12–13 NFR/tests | S1 p7–11; S2 p6–8 for P1/P2 details |
| 14–15 Roadmap / DoD | S1 p11–13; detailed task mapping is proposed |
| 16–18 Review/risks/agent | S1 p2, p12–13; D8 and agent workflow are additions |

**End of document.** No application code, migration, test or cloud deployment was executed as part of drafting this PRD. Source document status remains unverified until mentor review and implementation evidence.
