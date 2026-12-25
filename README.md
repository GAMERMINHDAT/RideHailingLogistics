# RideHailingLogistics — Hệ thống Đặt xe & Giao hàng Thời gian thực

Hệ thống đặt xe (`RIDE`) và giao hàng (`DELIVERY`) theo thời gian thực (mô hình Grab/Gojek) xây dựng trên **Spring Boot 4.2 (Java 17)**, **PostgreSQL**, **Redis (GEO + TTL + Pub/Sub)**, **WebSocket**, **Gmail SMTP**, **Nginx + Certbot SSL/WSS** và **GitHub Actions CI/CD**.

---

## 1. Công nghệ sử dụng

- **Backend:** Java 17, Spring Boot 4.2.0 (WebMVC, WebSocket, Data JPA, Data Redis, Security, Mail, Validation, Actuator)
- **Authentication:** JWT (`jjwt` 0.12.6), BCrypt, xác thực Email OTP (Gmail SMTP), hỗ trợ Google Login
- **Database & Cache:** PostgreSQL 16 (dữ liệu giao dịch, người dùng, chuyến, ví, outbox) + Redis 7 (Redis GEO tìm tài xế gần nhất, TTL OTP/timeout, Pub/Sub)
- **Frontend:** HTML5 + TailwindCSS + Leaflet.js + OpenStreetMap Nominatim (`src/main/resources/static/index.html`)
- **Load Test / Simulator:** Node.js (`scripts/simulate_drivers.js`) & Python (`scripts/simulate_drivers.py`) giả lập 100 tài xế gửi GPS & nhận chuyến qua WebSocket
- **Deploy & CI/CD:** Docker, Docker Compose, Nginx Reverse Proxy + SSL/WSS (Certbot), GitHub Actions

---

## 2. Cấu trúc dự án & Tác dụng từng thành phần

```text
RideHailingLogistics/
├── .github/workflows/deploy.yml       # CI/CD GitHub Actions: build Maven, push Docker image GHCR, SSH rolling update VPS
├── scripts/
│   ├── simulate_drivers.js            # Script Node.js giả lập 100 tài xế gửi GPS & tự nhận RIDE_OFFER qua WebSocket
│   └── simulate_drivers.py            # Script Python giả lập 100 tài xế gửi GPS & tự nhận RIDE_OFFER qua WebSocket
├── src/main/java/com/ridehailing/ridehailinglogistics/
│   ├── RideHailingLogisticsApplication.java  # Entry point Spring Boot (@EnableScheduling, @EnableAsync)
│   ├── config/                        # Cấu hình hạ tầng ứng dụng
│   │   ├── JacksonConfig.java         # Cấu hình Jackson ObjectMapper (JavaTimeModule, timezone Asia/Ho_Chi_Minh)
│   │   ├── RedisConfig.java           # Cấu hình RedisTemplate (String key, JSON value)
│   │   ├── SecurityConfig.java        # PasswordEncoder (BCrypt), CORS, SecurityFilterChain stateless
│   │   ├── WebMvcConfig.java          # Đăng ký AuthInterceptor cho các route /api/** (trừ auth, health, actuator, ws)
│   │   └── WebSocketConfig.java       # Đăng ký endpoint WebSocket /ws/driver và /ws/tracking
│   ├── security/                      # Xác thực JWT
│   │   ├── AuthInterceptor.java       # Kiểm tra header Authorization: Bearer <token>, gắn userId/username/role vào request
│   │   ├── JwtService.java            # Sinh và giải mã JWT cho AuthService
│   │   ├── JwtTokenService.java       # Xác thực & parse JWT cho AuthInterceptor
│   │   └── WebAuthConfig.java         # Cấu hình bổ sung Interceptor cho /api/v1/**
│   ├── controller/                    # Tầng REST API
│   │   ├── AuthController.java        # /api/v1/auth/* (register, verify-email, resend-otp, login, google)
│   │   ├── TripController.java        # /api/v1/trips/* (quote, get, customer/driver history, dispatch, accept, state, fail, cancel)
│   │   ├── PaymentController.java     # /api/v1/payments/* (cash, wallet, online/initiate, online/verify, online/resend-otp, refund)
│   │   ├── WalletController.java      # /api/v1/wallets/* (xem ví & lịch sử, topup/initiate, topup/confirm)
│   │   └── LocationController.java    # /api/v1/location/* (cập nhật vị trí tài xế, tìm tài xế gần nhất qua Redis GEO)
│   ├── service/                       # Tầng xử lý nghiệp vụ
│   │   ├── AuthService.java           # Validate đăng ký, sinh OTP 2 phút, xác thực email, đăng nhập JWT & Google
│   │   ├── MailService.java           # Gửi email OTP bất đồng bộ (@Async) cho đăng ký, thanh toán, nạp ví
│   │   ├── PricingService.java        # Tính khoảng cách Haversine, Surge Pricing động (cache Redis), cước phí
│   │   ├── TripService.java           # Tạo báo giá (giữ chuyến 5 phút), tra cứu, hủy chuyến (tự hoàn tiền nếu đã trả)
│   │   ├── DispatchService.java       # Matching Engine (Redis GEO -> push RIDE_OFFER WS), accept, state lifecycle, chia hoa hồng 80/20, failTrip tự hoàn tiền
│   │   ├── PaymentService.java        # Thanh toán CASH / WALLET / ONLINE OTP (hiệu lực 2 phút + gửi lại mã OTP)
│   │   ├── RefundService.java         # Hoàn tiền tự động vào ví khách hàng khi lỗi/hủy/không có tài xế
│   │   ├── WalletService.java         # Quản lý ví, lịch sử giao dịch, nạp tiền 2 bước qua OTP Gmail
│   │   ├── LocationService.java       # Ghi/tìm tọa độ tài xế trên Redis GEO (drivers:geo) và PostgreSQL
│   │   ├── OutboxService.java         # Lưu sự kiện domain vào bảng outbox_events
│   │   ├── OutboxWorker.java          # Scheduler mỗi 5s publish outbox_events lên Redis Pub/Sub
│   │   └── PaymentTimeoutScheduler.java # Scheduler mỗi 10s tự hủy các chuyến PENDING_PAYMENT quá hạn 5 phút
│   ├── websocket/                     # Xử lý kết nối WebSocket realtime
│   │   ├── SessionRegistry.java       # Quản lý session tài xế (driverSessions) và khách theo dõi (trackingSessions)
│   │   ├── DriverLocationHandler.java # /ws/driver?driverId=...: nhận GPS, nhận lệnh ACCEPT_TRIP, broadcast tracker
│   │   └── TripTrackingHandler.java   # /ws/tracking?driverId=...: khách hàng lắng nghe vị trí tài xế realtime
│   ├── entity/                        # JPA Entities ánh xạ bảng PostgreSQL
│   │   ├── User.java                  # Bảng users (khách hàng / tài xế / admin)
│   │   ├── Driver.java                # Bảng drivers (xe, biển số, trạng thái ONLINE/BUSY/OFFLINE, tọa độ)
│   │   ├── EmailVerification.java     # Bảng email_verifications (OTP đăng ký)
│   │   ├── Trip.java                  # Bảng trips (thông tin chuyến, cước, trạng thái chuyến & thanh toán)
│   │   ├── Payment.java               # Bảng payments (giao dịch thanh toán, OTP hash, hạn OTP)
│   │   ├── Refund.java                # Bảng refunds (lịch sử hoàn tiền)
│   │   ├── Wallet.java                # Bảng wallets (ví CUSTOMER / DRIVER / PLATFORM)
│   │   ├── WalletTransaction.java     # Bảng wallet_transactions (biến động số dư)
│   │   └── OutboxEvent.java           # Bảng outbox_events (JSONB event cho Outbox Pattern)
│   ├── repository/                    # Spring Data JPA Repositories cho 9 entity trên
│   ├── dto/                           # Request/Response DTOs cho auth, trip, payment, wallet & ApiResponse
│   └── exception/                     # Custom exceptions & GlobalExceptionHandler chuẩn hóa JSON lỗi
├── src/main/resources/
│   ├── application.yml                # Cấu hình dev (PostgreSQL, Redis, Gmail SMTP, JWT, OTP 2 phút, Pricing, Outbox)
│   ├── application-prod.yml           # Cấu hình profile production
│   └── static/index.html              # Giao diện Web đầy đủ (Auth OTP, Ví, Đặt chuyến, Thanh toán, Bản đồ Leaflet)
├── init.sql                           # Script khởi tạo schema PostgreSQL + dữ liệu mẫu (users, drivers, trips, wallets)
├── Dockerfile                         # Multi-stage build (JDK 17 build -> JRE 17 non-root runtime)
├── docker-compose.yml                 # Docker Compose môi trường local (PostgreSQL 16 + Redis 7)
├── docker-compose.prod.yml            # Docker Compose production (Nginx + Spring Boot + PostgreSQL + Redis + Certbot)
├── nginx.conf                         # Reverse Proxy, Rate Limiting, WebSocket Upgrade (/ws/), SSL/TLS
├── .env.prod.example                  # Mẫu biến môi trường cho production
└── pom.xml                            # Maven dependencies & build configuration
```

---

## 3. Luồng hoạt động chính

### 3.1. Xác thực & Bảo mật (Auth + JWT)
1. **Đăng ký (`POST /api/v1/auth/register`):** Kiểm tra họ tên viết hoa chữ cái đầu (≥ 2 từ), SĐT 10 số, Gmail `@gmail.com`, mật khẩu khớp → tạo user `PENDING_VERIFY` → gửi OTP 6 số (hạn 2 phút) qua Gmail.
2. **Xác thực & Gửi lại OTP:** Nhập OTP tại `/api/v1/auth/verify-email` để chuyển `ACTIVE` (hoặc gọi `/api/v1/auth/resend-otp` nếu quá 2 phút).
3. **Đăng nhập (`POST /api/v1/auth/login` hoặc `/google`):** Trả về `accessToken` (JWT). Mọi API nghiệp vụ yêu cầu header `Authorization: Bearer <token>`, nếu thiếu/sai sẽ bị `AuthInterceptor` chặn với `401 Unauthorized`.

### 3.2. Đặt chuyến, Thanh toán (OTP 2 phút) & Ghép tài xế
1. **Tạo báo giá (`POST /api/v1/trips/quote`):** `PricingService` tính khoảng cách Haversine, tính hệ số `surgeMultiplier` động theo mật độ tài xế (cache Redis 30s), tạo `Trip` ở trạng thái `PENDING_PAYMENT` (giữ chỗ 5 phút).
2. **Thanh toán (`PaymentService`):**
   - **Ví ảo (`/api/v1/payments/wallet`):** Trừ số dư ví `CUSTOMER` → `PAID` → `MATCHING`.
   - **Tiền mặt (`/api/v1/payments/cash`):** Xác nhận trả tiền mặt → `PAID` → `MATCHING`.
   - **Online OTP (`/api/v1/payments/online/initiate` → `/verify`):** Gửi OTP 6 số về Gmail (**hiệu lực 2 phút**). Nếu quá 2 phút, hệ thống từ chối mã cũ nhưng vẫn giữ chuyến để người dùng bấm **"Lấy lại mã xác thực"** (`POST /api/v1/payments/online/resend-otp`).
3. **Matching Engine (`DispatchService`):** Ngay sau khi thanh toán thành công, hệ thống quét `LocationService.findNearbyDrivers` trên Redis GEO (bán kính 5km, mở rộng 15km), chọn tài xế `ONLINE` gần nhất và đẩy `RIDE_OFFER` qua WebSocket `/ws/driver?driverId=...`.
4. **Kịch bản tốt (Happy Path):** Tài xế nhận chuyến (`ACCEPT_TRIP` qua WS hoặc `POST /api/v1/trips/{id}/accept`) → `ACCEPTED` → `PICKING_UP` → `IN_TRIP` → `COMPLETED`. Khi hoàn thành, hệ thống cộng **80%** cước vào ví tài xế (`DRIVER_EARNING`) và **20%** vào ví nền tảng (`PLATFORM_COMMISSION`).
5. **Kịch bản xấu (Tự động hoàn tiền vào ví):**
   - **Không có tài xế (`NO_DRIVER_FOUND`):** Tự động hoàn tiền 100% vào ví khách hàng (`paymentStatus = REFUNDED`).
   - **Lỗi đón khách / giao hàng (`POST /api/v1/trips/{id}/fail?reason=DELIVERY_FAILED` hoặc `PICKUP_FAILED`):** Giải phóng tài xế về `ONLINE`, hủy chuyến và tự động hoàn tiền vào ví khách hàng.
   - **Hủy chuyến sau khi đã thanh toán (`POST /api/v1/trips/{id}/cancel`):** Tự động hoàn tiền cho giao dịch `ONLINE` / `WALLET`.
   - **Quá hạn thanh toán 5 phút:** `PaymentTimeoutScheduler` tự động hủy chuyến (`PAYMENT_TIMEOUT`).

---

## 4. Hướng dẫn chạy Local (Development)

### Bước 1: Khởi động PostgreSQL & Redis
```powershell
docker compose up -d
```

### Bước 2: Tạo file `.env` (không commit lên Git)
Tạo file `.env` ở thư mục gốc với các biến cần thiết:
```env
POSTGRES_PASSWORD=dat03122005
MAIL_USERNAME=your-gmail@gmail.com
MAIL_APP_PASSWORD=your-gmail-app-password
JWT_SECRET=change-me-in-production-please-use-64-bytes-secret-key
```

### Bước 3: Chạy Spring Boot Backend
```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
.\mvnw.cmd spring-boot:run
```
Truy cập giao diện web tại: **http://localhost:8080**

### Bước 4: Chạy giả lập 100 tài xế (Tùy chọn)
```bash
# Python
python scripts/simulate_drivers.py

# Hoặc Node.js (cài ws trước nếu chưa có: npm install ws)
node scripts/simulate_drivers.js
```

---

## 5. Hướng dẫn Deploy lên VPS (Production)

1. Chuẩn bị file `.env.prod` trên VPS từ mẫu `.env.prod.example` (điền `DOMAIN`, `POSTGRES_PASSWORD`, `MAIL_USERNAME`, `MAIL_APP_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`).
2. Mở các cổng Firewall trên VPS: `22` (SSH), `80` (HTTP), `443` (HTTPS/WSS).
3. Khởi chạy toàn bộ stack (Nginx + App + PostgreSQL + Redis):
   ```bash
   docker compose -f docker-compose.prod.yml up -d --build
   ```
4. Cấp chứng chỉ SSL Let's Encrypt (nếu dùng domain thật):
   ```bash
   docker compose -f docker-compose.prod.yml --profile ssl up -d certbot
   ```
5. **CI/CD (`.github/workflows/deploy.yml`):** Khi push lên nhánh `main`, GitHub Actions tự động build JAR, đóng gói Docker image lên GHCR và SSH vào VPS chạy `docker compose pull` + `docker compose up -d --no-deps app` (rolling update).
