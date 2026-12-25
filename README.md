# RideHailingLogistics — Hệ thống Đặt xe & Giao hàng Thời gian thực

Hệ thống đặt xe (`RIDE`) và giao hàng (`DELIVERY`) theo thời gian thực (mô hình Grab/Gojek) xây dựng bằng **Spring Boot 4.2 (Java 17)**, **PostgreSQL 16**, **Redis 7 (GEO + TTL + Pub/Sub)**, **WebSocket**, **Gmail SMTP**, **Nginx + Certbot SSL/WSS** và **GitHub Actions CI/CD**.

---

## 1. Bảng các ứng dụng, phần mềm & công nghệ đã triển khai

| STT | Ứng dụng / Phần mềm / Công cụ | Vai trò & Tác dụng trong dự án |
|---|---|---|
| 1 | **Java 17 & Spring Boot 4.2.0** | Nền tảng Backend chính xử lý REST API, WebSocket, JPA/Hibernate, Validation, Scheduling và Security. |
| 2 | **PostgreSQL 16** | Cơ sở dữ liệu quan hệ chính lưu `users`, `drivers`, `trips`, `payments`, `refunds`, `wallets`, `wallet_transactions`, `email_verifications`, `outbox_events` (JSONB). |
| 3 | **Redis 7** | • **Redis GEO (`drivers:geo`):** Lưu tọa độ tài xế và tìm tài xế gần nhất trong bán kính X km với độ trễ cực thấp.<br>• **Key-Value TTL:** Lưu OTP thanh toán/nạp ví, đếm số lần nhập sai OTP, giữ timeout chuyến (`trip:pay:timeout:*`), cache hệ số Surge (`pricing:surge:*`).<br>• **Redis Pub/Sub:** Kênh phát sự kiện từ `OutboxWorker` (`events:trips.*`, `events:payment.*`). |
| 4 | **Nginx (Alpine)** | **API Gateway & WebSocket Reverse Proxy** trên VPS: điều hướng `/api/` và `/ws/` (hỗ trợ `Upgrade: websocket`), giới hạn tốc độ request (Rate Limiting), nén Gzip và chấm dứt SSL/TLS. |
| 5 | **Certbot (Let's Encrypt)** | Cấp và tự động gia hạn chứng chỉ SSL miễn phí cho domain thật để chạy **HTTPS** và **WSS (Secure WebSocket)** an toàn trên trình duyệt/mobile. |
| 6 | **Docker & Docker Compose** | Đóng gói ứng dụng Spring Boot (`Dockerfile` multi-stage build) và dựng đồng bộ toàn bộ hạ tầng (`docker-compose.yml` cho local, `docker-compose.prod.yml` cho VPS). |
| 7 | **GitHub Actions** | Tự động hóa **CI/CD** (`.github/workflows/deploy.yml`): build Maven, đóng gói & đẩy Docker image lên GHCR, SSH vào VPS thực hiện rolling update không gián đoạn. |
| 8 | **Gmail SMTP** | Gửi email chứa mã OTP 6 số (hiệu lực 2 phút) cho luồng đăng ký tài khoản, thanh toán Online và nạp tiền vào ví ảo. |
| 9 | **JWT (`jjwt` 0.12.6) & BCrypt** | Mã hóa mật khẩu người dùng (BCrypt) và cấp/kiểm tra `accessToken` JWT cho mọi API được bảo vệ qua `AuthInterceptor`. |
| 10 | **Leaflet.js & OpenStreetMap (Nominatim)** | Hiển thị bản đồ tương tác trên trình duyệt (`index.html`), tìm kiếm/chọn địa điểm đón-trả và vẽ marker tài xế di chuyển realtime qua WebSocket. |
| 11 | **Node.js (`ws`) & Python (`websockets`)** | Chạy script giả lập **100 tài xế ảo** di chuyển GPS liên tục mỗi 3–5 giây và tự động nhận `RIDE_OFFER` qua WebSocket để kiểm thử chịu tải trên VPS/local. |
| 12 | **Maven (`mvnw`)** | Quản lý thư viện, biên dịch mã nguồn Java và đóng gói file JAR thực thi. |

---

## 2. Sơ đồ Kiến trúc & Cơ chế hoạt động

### 2.1. Sơ đồ kiến trúc tổng quan (Cải tiến & Chi tiết hóa)

```mermaid
flowchart TB
    subgraph Clients["Ứng dụng & Script giả lập"]
        C["Customer Web/App\n(Leaflet + REST + WS Tracking)"]
        D["Driver App / 100-Driver Simulator\n(Node.js / Python WebSocket)"]
    end

    subgraph Edge["Gateway & Bảo mật (VPS)"]
        NX["Nginx Reverse Proxy\nHTTPS / WSS + Rate Limit + Certbot SSL"]
    end

    subgraph Backend["Spring Boot Application (Modular Services)"]
        AUTH["Auth & Profile Module\n(JWT + BCrypt + Gmail OTP 2m)"]
        TRIP["Trip & Dispatch Engine\n(State Machine + Matching)"]
        PRICE["Dynamic Pricing Module\n(Haversine + Surge Cache)"]
        LOC["Location Tracking Module\n(REST + WebSocket Handlers)"]
        PAY["Payment, Wallet & Refund\n(Wallet / Cash / Online OTP 2m)"]
        OUTBOX["Outbox Worker & Timeout Scheduler\n(Poll 5s / 10s)"]
    end

    subgraph Data["Lưu trữ & Messaging"]
        PG[("PostgreSQL 16\nUsers, Trips, Wallets, Outbox")]
        RD[("Redis 7\nGEO Index, OTP TTL, Pub/Sub")]
        SMTP["Gmail SMTP Server"]
    end

    C -- "HTTPS REST + WSS /ws/tracking" --> NX
    D -- "WSS /ws/driver?driverId=..." --> NX
    NX --> AUTH & TRIP & LOC & PAY

    TRIP --> PRICE
    TRIP --> LOC
    PAY --> TRIP
    AUTH & PAY --> SMTP

    LOC -- "GEOADD / GEOSEARCH" --> RD
    PRICE -- "Cache Surge 30s" --> RD
    PAY -- "OTP TTL 2m" --> RD
    OUTBOX -- "Publish Events" --> RD

    AUTH & TRIP & PAY & OUTBOX <--> PG
```

> **Ghi chú kiến trúc:** Các nghiệp vụ trong dự án được tách thành các module độc lập rõ ràng theo domain (`Auth`, `Location`, `Pricing`, `Trip/Dispatch`, `Payment/Wallet/Refund`, `Outbox`) và giao tiếp sự kiện bất đồng bộ thông qua bảng `outbox_events` kết hợp **Redis Pub/Sub**, sẵn sàng tách thành các microservice riêng khi mở rộng tải.

### 2.2. Máy trạng thái Chuyến xe (Trip State Machine)

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: Tạo báo giá (giữ chỗ 5 phút)
    PENDING_PAYMENT --> MATCHING: Thanh toán thành công\n(Wallet / Cash / Online OTP 2m)
    PENDING_PAYMENT --> CANCELLED: Quá hạn 5p hoặc sai OTP > 5 lần

    MATCHING --> ACCEPTED: Tài xế gần nhất nhận chuyến\n(WS ACCEPT_TRIP / REST)
    MATCHING --> NO_DRIVER_FOUND: Không có tài xế ONLINE\n-> Tự động hoàn tiền
    MATCHING --> CANCELLED: Khách hủy -> Tự động hoàn tiền

    ACCEPTED --> PICKING_UP: Tài xế đang đến đón
    PICKING_UP --> IN_TRIP: Bắt đầu chở khách / giao hàng
    IN_TRIP --> COMPLETED: Hoàn thành\n-> Cộng 80% ví tài xế, 20% nền tảng

    ACCEPTED --> CANCELLED: Lỗi đón/giao hàng (PICKUP/DELIVERY_FAILED)\n-> Giải phóng tài xế + Tự động hoàn tiền
    PICKING_UP --> CANCELLED: Lỗi đón/giao hàng -> Tự động hoàn tiền
    IN_TRIP --> CANCELLED: Lỗi giao hàng -> Tự động hoàn tiền
```

### 2.3. Luồng tuần tự Đặt chuyến, OTP 2 phút & Hoàn tiền

```mermaid
sequenceDiagram
    actor User as Khách hàng
    participant API as Backend API
    participant Redis as Redis (GEO & TTL)
    participant DB as PostgreSQL
    participant Mail as Gmail SMTP
    actor Driver as Tài xế (WebSocket)

    User->>API: POST /api/v1/trips/quote
    API->>Redis: Kiểm tra mật độ tài xế (Surge)
    API->>DB: Lưu Trip (PENDING_PAYMENT, 5 phút)
    API-->>User: Trả tripId + estimatedFare

    alt Thanh toán Online OTP (2 phút)
        User->>API: POST /api/v1/payments/online/initiate
        API->>Redis: Lưu pay:otp:{id} (TTL 2 phút)
        API->>Mail: Gửi OTP 6 số về Gmail
        opt Quá 2 phút chưa nhập
            User->>API: POST /api/v1/payments/online/resend-otp
            API->>Mail: Gửi OTP mới (2 phút)
        end
        User->>API: POST /api/v1/payments/online/verify
    else Thanh toán Ví ảo / Tiền mặt
        User->>API: POST /api/v1/payments/wallet (hoặc /cash)
    end

    API->>Redis: GEOSEARCH drivers:geo (5km -> 15km)
    alt Tìm thấy tài xế ONLINE
        API-->>Driver: Push RIDE_OFFER qua /ws/driver
        Driver->>API: ACCEPT_TRIP -> ACCEPTED
        alt Kịch bản tốt
            API->>DB: COMPLETED -> +80% ví tài xế, +20% nền tảng
        else Kịch bản xấu (PICKUP_FAILED / DELIVERY_FAILED)
            API->>DB: CANCELLED + Tự động hoàn 100% về ví khách
        end
    else Không có tài xế
        API->>DB: NO_DRIVER_FOUND + Tự động hoàn 100% về ví khách
    end
```

---

## 3. Cấu trúc thư mục dự án & Tác dụng từng file

```text
RideHailingLogistics/
├── .github/workflows/deploy.yml       # CI/CD GitHub Actions: build Maven, push Docker image GHCR, SSH rolling update VPS
├── scripts/
│   ├── simulate_drivers.js            # Script Node.js giả lập 100 tài xế gửi GPS & tự nhận RIDE_OFFER qua WebSocket
│   └── simulate_drivers.py            # Script Python giả lập 100 tài xế gửi GPS & tự nhận RIDE_OFFER qua WebSocket
├── src/main/java/com/ridehailing/ridehailinglogistics/
│   ├── RideHailingLogisticsApplication.java  # Entry point Spring Boot (@EnableScheduling, @EnableAsync)
│   ├── config/                        # Cấu hình hạ tầng ứng dụng
│   │   ├── JacksonConfig.java         # Cấu hình ObjectMapper (JavaTimeModule, timezone Asia/Ho_Chi_Minh)
│   │   ├── RedisConfig.java           # Cấu hình RedisTemplate (String key, JSON value)
│   │   ├── SecurityConfig.java        # PasswordEncoder (BCrypt), CORS, SecurityFilterChain stateless
│   │   ├── WebMvcConfig.java          # Đăng ký AuthInterceptor cho /api/** (trừ auth, health, actuator, ws)
│   │   └── WebSocketConfig.java       # Đăng ký endpoint WebSocket /ws/driver và /ws/tracking
│   ├── security/                      # Xác thực JWT
│   │   ├── AuthInterceptor.java       # Kiểm tra header Authorization: Bearer <token>, gắn userId/username/role
│   │   ├── JwtService.java            # Sinh và giải mã JWT cho AuthService
│   │   ├── JwtTokenService.java       # Xác thực & parse JWT cho AuthInterceptor
│   │   └── WebAuthConfig.java         # Cấu hình bổ sung Interceptor cho /api/v1/**
│   ├── controller/                    # Tầng REST API
│   │   ├── AuthController.java        # /api/v1/auth/* (register, verify-email, resend-otp, login, google)
│   │   ├── TripController.java        # /api/v1/trips/* (quote, get, customer/driver, dispatch, accept, state, fail, cancel)
│   │   ├── PaymentController.java     # /api/v1/payments/* (cash, wallet, online/initiate, verify, resend-otp, refund)
│   │   ├── WalletController.java      # /api/v1/wallets/* (xem ví & lịch sử, topup/initiate, topup/confirm)
│   │   └── LocationController.java    # /api/v1/location/* (cập nhật vị trí tài xế, tìm tài xế gần nhất)
│   ├── service/                       # Tầng xử lý nghiệp vụ
│   │   ├── AuthService.java           # Validate đăng ký, sinh OTP 2 phút, xác thực email, đăng nhập JWT & Google
│   │   ├── MailService.java           # Gửi email OTP bất đồng bộ (@Async) cho đăng ký, thanh toán, nạp ví
│   │   ├── PricingService.java        # Tính khoảng cách Haversine, Surge Pricing động (cache Redis 30s), cước phí
│   │   ├── TripService.java           # Tạo báo giá (giữ 5 phút), tra cứu, hủy chuyến (tự hoàn tiền nếu đã trả)
│   │   ├── DispatchService.java       # Matching Engine (Redis GEO -> WS RIDE_OFFER), accept, state, hoa hồng 80/20, failTrip
│   │   ├── PaymentService.java        # Thanh toán CASH / WALLET / ONLINE OTP (2 phút + gửi lại mã OTP)
│   │   ├── RefundService.java         # Hoàn tiền tự động vào ví khách hàng khi lỗi/hủy/không có tài xế
│   │   ├── WalletService.java         # Quản lý ví, lịch sử giao dịch, nạp tiền 2 bước qua OTP Gmail
│   │   ├── LocationService.java       # Ghi/tìm tọa độ tài xế trên Redis GEO (drivers:geo) và PostgreSQL
│   │   ├── OutboxService.java         # Lưu sự kiện domain vào bảng outbox_events
│   │   ├── OutboxWorker.java          # Scheduler mỗi 5s publish outbox_events lên Redis Pub/Sub
│   │   └── PaymentTimeoutScheduler.java # Scheduler mỗi 10s tự hủy chuyến PENDING_PAYMENT quá hạn 5 phút
│   ├── websocket/                     # Xử lý kết nối WebSocket realtime
│   │   ├── SessionRegistry.java       # Quản lý session tài xế (driverSessions) và khách theo dõi (trackingSessions)
│   │   ├── DriverLocationHandler.java # /ws/driver?driverId=...: nhận GPS, nhận ACCEPT_TRIP, broadcast tracker
│   │   └── TripTrackingHandler.java   # /ws/tracking?driverId=...: khách hàng lắng nghe vị trí tài xế realtime
│   ├── entity/                        # JPA Entities (User, Driver, EmailVerification, Trip, Payment, Refund, Wallet, WalletTransaction, OutboxEvent)
│   ├── repository/                    # Spring Data JPA Repositories cho 9 entity
│   ├── dto/                           # Request/Response DTOs & ApiResponse chuẩn hóa
│   └── exception/                     # Custom exceptions & GlobalExceptionHandler
├── src/main/resources/
│   ├── application.yml                # Cấu hình dev (PostgreSQL, Redis, Gmail SMTP, JWT, OTP 2 phút, Pricing)
│   ├── application-prod.yml           # Cấu hình profile production
│   └── static/index.html              # Giao diện Web (Auth OTP, Ví, Đặt chuyến, Kịch bản tốt/xấu, Bản đồ Leaflet)
├── init.sql                           # Script khởi tạo schema PostgreSQL + dữ liệu mẫu
├── Dockerfile                         # Multi-stage build (JDK 17 build -> JRE 17 non-root runtime)
├── docker-compose.yml                 # Docker Compose môi trường local (PostgreSQL 16 + Redis 7)
├── docker-compose.prod.yml            # Docker Compose production (Nginx + Spring Boot + PostgreSQL + Redis + Certbot)
├── nginx.conf                         # Reverse Proxy, Rate Limiting, WebSocket Upgrade (/ws/), SSL/TLS
├── .env.prod.example                  # Mẫu biến môi trường cho production
└── pom.xml                            # Maven dependencies & build configuration
```

---

## 4. Danh sách API & WebSocket chính

| Nhóm | Method & Endpoint | Auth | Mô tả |
|---|---|---|---|
| **Auth** | `POST /api/v1/auth/register` | Public | Đăng ký tài khoản (validate tên, SĐT, Gmail, confirmPassword) & gửi OTP 2 phút |
| | `POST /api/v1/auth/verify-email` | Public | Xác thực OTP Gmail (`PENDING_VERIFY` → `ACTIVE`) |
| | `POST /api/v1/auth/resend-otp` | Public | Gửi lại mã OTP đăng ký mới |
| | `POST /api/v1/auth/login` | Public | Đăng nhập bằng email/username + mật khẩu, trả `accessToken` JWT |
| | `POST /api/v1/auth/google` | Public | Đăng nhập / tạo tài khoản nhanh qua Google |
| **Trip** | `POST /api/v1/trips/quote` | Bearer | Tính khoảng cách, Surge động, giá cước & giữ chuyến 5 phút |
| | `GET /api/v1/trips/{tripId}` | Bearer | Xem chi tiết chuyến |
| | `GET /api/v1/trips/customer/{id}` | Bearer | Lịch sử chuyến của khách hàng |
| | `GET /api/v1/trips/driver/{id}` | Bearer | Lịch sử chuyến của tài xế |
| | `POST /api/v1/trips/{tripId}/accept?driverId=` | Bearer | Tài xế nhận chuyến (`MATCHING` → `ACCEPTED`) |
| | `POST /api/v1/trips/{tripId}/state?state=` | Bearer | Chuyển trạng thái (`PICKING_UP`, `IN_TRIP`, `COMPLETED`) |
| | `POST /api/v1/trips/{tripId}/fail?reason=` | Bearer | Báo lỗi đón/giao hàng (`PICKUP_FAILED`/`DELIVERY_FAILED`) & tự hoàn tiền |
| | `POST /api/v1/trips/{tripId}/cancel?reason=` | Bearer | Hủy chuyến & tự hoàn tiền (nếu đã thanh toán Online/Ví) |
| **Payment** | `POST /api/v1/payments/wallet` | Bearer | Thanh toán chuyến bằng ví ảo |
| | `POST /api/v1/payments/cash` | Bearer | Xác nhận thanh toán tiền mặt |
| | `POST /api/v1/payments/online/initiate` | Bearer | Khởi tạo thanh toán Online & gửi OTP 2 phút về Gmail |
| | `POST /api/v1/payments/online/verify` | Bearer | Xác thực OTP thanh toán Online |
| | `POST /api/v1/payments/online/resend-otp` | Bearer | Gửi lại mã OTP thanh toán mới khi quá 2 phút |
| | `POST /api/v1/payments/refund` | Bearer | Hoàn tiền thủ công cho chuyến đã thanh toán Online/Ví |
| **Wallet** | `GET /api/v1/wallets/customer/{id}` | Bearer | Xem số dư ví & lịch sử giao dịch |
| | `POST /api/v1/wallets/topup/initiate` | Bearer | Khởi tạo nạp tiền ví & gửi OTP về Gmail |
| | `POST /api/v1/wallets/topup/confirm` | Bearer | Xác nhận OTP nạp tiền vào ví |
| **Location** | `POST /api/v1/location/driver/{id}` | Bearer | Cập nhật tọa độ tài xế vào Redis GEO & DB |
| | `GET /api/v1/location/nearby` | Bearer | Tìm tài xế quanh bán kính X km bằng Redis GEO |
| **WebSocket** | `ws(s)://.../ws/driver?driverId={id}` | WS | Tài xế gửi GPS, nhận `RIDE_OFFER`, gửi `ACCEPT_TRIP` |
| | `ws(s)://.../ws/tracking?driverId={id}` | WS | Khách hàng theo dõi vị trí tài xế realtime (< 500ms) |

---

## 5. Hướng dẫn chạy Local (Development)

### Bước 1: Khởi động PostgreSQL & Redis
```powershell
docker compose up -d
```

### Bước 2: Tạo file `.env` (không commit lên Git)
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

### Bước 4: Chạy giả lập 100 tài xế (Demo & Chịu tải)
```bash
# Python
python scripts/simulate_drivers.py

# Hoặc Node.js (cài ws trước nếu chưa có: npm install ws)
node scripts/simulate_drivers.js
```

---

## 6. Hướng dẫn Deploy lên VPS (Production)

1. Chuẩn bị Cloud VPS (Ubuntu 22.04 LTS, có IP Public tĩnh), mở các cổng Firewall: `22` (SSH), `80` (HTTP), `443` (HTTPS/WSS).
2. Tạo file `.env.prod` từ mẫu `.env.prod.example` trên VPS.
3. Chạy toàn bộ stack bằng Docker Compose:
   ```bash
   docker compose -f docker-compose.prod.yml up -d --build
   ```
4. Bật SSL/WSS với Certbot (khi đã trỏ domain về IP VPS):
   ```bash
   docker compose -f docker-compose.prod.yml --profile ssl up -d certbot
   ```
5. **CI/CD Rolling Update (`.github/workflows/deploy.yml`):** Khi push lên nhánh `main`, GitHub Actions tự động build JAR, đẩy Docker image lên GHCR và SSH vào VPS chạy `docker compose pull` + `docker compose up -d --no-deps app`.
