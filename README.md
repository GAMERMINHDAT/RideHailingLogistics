# RideHailingLogistics
# 🚗 Ride-Hailing & Logistics System

[![CI](https://github.com/GAMERMINHDAT/RideHailingLogistics/actions/workflows/ci.yml/badge.svg)](https://github.com/GAMERMINHDAT/RideHailingLogistics/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-brightgreen)
![Docker](https://img.shields.io/badge/Docker-Compose-blue)
![License](https://img.shields.io/badge/License-Educational-lightgrey)

> **Đề tài 2:** Thiết kế và phát triển hệ thống Đặt xe & Giao hàng theo yêu cầu thời gian thực (mô hình Grab/Gojek) trên kiến trúc Microservices.
>
> **Repository:** [https://github.com/GAMERMINHDAT/RideHailingLogistics](https://github.com/GAMERMINHDAT/RideHailingLogistics)

---

## 📑 Mục lục

1. [Quick Start (Local Dev)](#-quick-start-local-dev)
2. [Hướng dẫn từng bước: Build → Test → Chạy → Deploy](#1-hướng-dẫn-từng-bước-build--test--chạy--deploy)
3. [Tổng quan về đề tài](#2-tổng-quan-về-đề-tài)
4. [Phân tích kiến trúc Microservices](#3-phân-tích-kiến-trúc-microservices)
5. [Bảng đối chiếu: Yêu cầu / Đã làm / Khác biệt](#4-bảng-đối-chiếu-yêu-cầu--đã-làm--khác-biệt)
6. [Hướng dẫn triển khai lên VPS thực tế](#5-hướng-dẫn-triển-khai-lên-server-vps-thực-tế)
7. [Tiêu chí đánh giá & Yêu cầu bài làm](#6-tiêu-chí-đánh-giá--yêu-cầu-bài-làm)
8. [Tài liệu & Công nghệ sử dụng](#-tài-liệu--công-nghệ-sử-dụng)

---

## 🚀 Quick Start (Local Dev)

```powershell
# 1. Clone repository
git clone https://github.com/GAMERMINHDAT/RideHailingLogistics.git
cd RideHailingLogistics

# 2. Sinh file .env (JWT_SECRET, INTERNAL_KEY, RABBITMQ_PASSWORD, mật khẩu DB/Redis)
.\scripts\gen-env.ps1

# 3. Build + chạy hạ tầng và toàn bộ 7 service
docker compose --profile apps up -d --build

# 4. Đợi service khởi động (~30-60s)
Start-Sleep -Seconds 30

# 5. Kiểm tra sức khỏe
curl http://localhost:8000/api/v1/health   # API Gateway
curl http://localhost:8001/api/v1/health   # WS Gateway
docker compose ps                          # Tất cả phải "healthy"

# 6. Chạy E2E test
.\tools\e2e\run-e2e.ps1
```

> ⚠️ **Lưu ý:** Không commit file `.env` lên Git. Script `gen-env.ps1` chỉ sinh file khi chưa tồn tại, không ghi đè cấu hình cũ.

---

## 1. Hướng dẫn từng bước: Build → Test → Chạy → Deploy

### 1.1. Yêu cầu môi trường

| Thành phần | Phiên bản | Ghi chú |
| :--- | :--- | :--- |
| **Java** | 21 (Eclipse Temurin / OpenJDK) | Bắt buộc (Virtual Threads) |
| **Maven** | 3.9+ | Build đa module |
| **Docker** | Engine 29.x (Docker Desktop) | Chạy container & Testcontainers |
| **Shell** | PowerShell 5.1+ (Windows) / Bash (Linux/macOS) | Chạy script tiện ích |
| **Python** | 3.10+ | Chỉ cần cho Load Test |

### 1.2. Chuẩn bị biến môi trường (chỉ 1 lần)

```powershell
# Sinh .env với các secret ngẫu nhiên (KHÔNG ghi đè nếu đã có)
.\scripts\gen-env.ps1
```

File `.env` chứa tối thiểu:

| Biến môi trường | Vai trò | Bắt buộc |
| :--- | :--- | :---: |
| `JWT_SECRET` | Ký và xác thực JWT | ✅ |
| `INTERNAL_KEY` | Bảo vệ Internal API giữa các service (`X-Internal-Key`) | ✅ |
| `RABBITMQ_PASSWORD` | Mật khẩu RabbitMQ | ✅ (thiếu → service không khởi động) |
| `POSTGRES_PASSWORD` | Mật khẩu gốc Postgres | ✅ |
| `*_DB_PASSWORD` | `USER_`, `LOCATION_`, `DISPATCH_`, `PAYMENT_DB_PASSWORD` | ✅ |
| `REDIS_PASSWORD` | Mật khẩu Redis | ✅ |
| `CORS_ALLOWED_ORIGINS` | Domain được phép gọi API | ✅ |
| `IMAGE_TAG` | Tag Docker image khi build/pull | ✅ |

### 1.3. Build (biên dịch)

```powershell
# Build tất cả module, bỏ qua test
mvn clean package -DskipTests

# Build một module cụ thể
mvn -pl user-service clean package -DskipTests
```

> 🔒 **Maven Enforcer Plugin:** Tự động chạy mỗi lần build để **cấm phụ thuộc cross-module** (`com.ridehailing:*`). Mỗi service phải độc lập hoàn toàn; vi phạm sẽ làm build **FAIL**.

### 1.4. Test

```powershell
# Unit test toàn bộ
mvn test

# Unit test một module / một test class
mvn -pl dispatch-service test
mvn -pl dispatch-service test -Dtest=TripStateMachineTest

# Integration test (cần Docker đang chạy để khởi động Testcontainers)
mvn verify -DskipITs=false

# Kiểm tra hợp đồng giữa docs/contracts và bản copy trong mỗi service
.\scripts\check-contracts.ps1
```

### 1.5. Chạy hệ thống (Docker Compose — Dev)

**Profiles có sẵn:** `apps` (7 service), `ha` (replica `ws-gateway` thứ 2)

```powershell
# Chỉ hạ tầng (Postgres + Redis + RabbitMQ)
docker compose up -d

# Toàn bộ 7 service (kèm hạ tầng), build image tại chỗ
docker compose --profile apps up -d --build

# Thêm replica ws-gateway thứ 2 (tùy chọn, profile ha)
docker compose --profile apps --profile ha up -d --build

# Xem trạng thái / logs
docker compose ps
docker compose logs -f api-gateway
docker compose logs -f dispatch-service
```

#### Danh sách Service & Cổng

| Service | Cổng (Host) | Database | Vai trò chính |
| :--- | :---: | :--- | :--- |
| `api-gateway` | **8000** | — | REST API Gateway, routing, JWT filter |
| `ws-gateway` | **8001** | — | WebSocket persistent 2 chiều (Driver/Customer) |
| `user-service` | 8081 | `user` | Tài khoản, hồ sơ tài xế, trạng thái Online/Offline |
| `location-service` | 8082 | `location` | Nhận GPS stream, Redis GEO, lưu vị trí mới nhất |
| `dispatch-service` | 8083 | `dispatch` | Matching Engine + State Machine chuyến đi |
| `pricing-service` | 8084 | — (chỉ Redis) | Tính cước + Surge Pricing theo geohash |
| `payment-service` | 8085 | `payment` | Ví điện tử, hoa hồng, settlement |

> 🔐 **Bảo mật mạng:** Chỉ `api-gateway` (`8000`) và `ws-gateway` (`8001`) bind cổng ra host (`127.0.0.1`). Các service nội bộ chỉ giao tiếp qua mạng Docker nội bộ, **không mở ra ngoài**. RabbitMQ (`5672`) dùng cho event bus nội bộ — **không expose** ra host.

#### Kiểm tra sức khỏe

```powershell
curl http://localhost:8000/api/v1/health
curl http://localhost:8001/api/v1/health
```

#### Dừng / Dọn dẹp

```powershell
# Dừng service, giữ lại hạ tầng
docker compose --profile apps stop

# Dừng tất cả, giữ volume dữ liệu
docker compose --profile apps down

# Xóa cả volume (mất toàn bộ dữ liệu)
docker compose --profile apps down -v
```

### 1.6. E2E Test

> **Yêu cầu:** Hệ thống đang chạy (`docker compose --profile apps up -d`)

```powershell
.\tools\e2e\run-e2e.ps1
```

| # | Kịch bản | Mô tả kiểm thử |
| :---: | :--- | :--- |
| 1 | **Happy Path** | Customer đặt xe → Ghép tài xế gần nhất → Chuyến hoàn thành → Ví cập nhật |
| 2 | **No Driver Found** | Không có tài xế trong bán kính → Chuyển trạng thái `NO_DRIVER_FOUND` |
| 3 | **Cancellation** | Hủy chuyến trước/sau khi tài xế nhận chuyến (`ACCEPTED`) |
| 4 | **Insufficient Balance** | Customer không đủ tiền → Payment thất bại, rollback trạng thái |

### 1.7. Load Test (100 tài xế ảo)

```powershell
cd tools\loadtest
pip install websockets httpx

python prepare.py 100                             # Đăng ký 100 tài xế → tokens.json
python drivers.py --drivers 100 --duration 300    # Giả lập gửi GPS (Terminal 1)
python latency.py --duration 300                  # Đo độ trễ E2E (Terminal 2)
```

Kết quả đo được ghi lại vào `tools/evidence/latency_*.json` để đưa vào báo cáo.

### 1.8. Deploy Production (Manual GHCR Push/Pull)

Quy trình thực tế (không dùng auto-deploy SSH):

```bash
# ==========================================
# LOCAL: Build & Push lên GHCR
# ==========================================
docker login ghcr.io -u <github-username> -p <PAT>

# Build tất cả images (dev compose)
docker compose -f docker-compose.yml build --profile apps --profile ha

# Push tất cả images
docker compose -f docker-compose.yml push --profile apps --profile ha

# Hoặc build & push với tag cụ thể
IMAGE_TAG=v1.0.1 docker compose -f docker-compose.yml build --profile apps --profile ha
IMAGE_TAG=v1.0.1 docker compose -f docker-compose.yml push --profile apps --profile ha
```

```bash
# ==========================================
# VPS: Pull & Run
# ==========================================
# 1. Clone repo & chuẩn bị .env, infra/
git clone https://github.com/GAMERMINHDAT/RideHailingLogistics.git
cd RideHailingLogistics
cp .env.example .env  # Điền giá trị thực tế

# 2. Login GHCR (dùng PAT có quyền read:packages)
docker login ghcr.io -u <github-username> -p <PAT-read>

# 3. Pull images
docker compose -f docker-compose.prod.yml pull

# 4. Khởi chạy Production stack
docker compose -f docker-compose.prod.yml up -d

# 5. Kiểm tra sức khỏe
docker compose -f docker-compose.prod.yml ps
curl http://ridehailing.duckdns.org/api/v1/health
```

**Cập nhật phiên bản mới trên VPS (Rolling Update):**

```bash
IMAGE_TAG=v1.0.2 docker compose -f docker-compose.prod.yml pull
IMAGE_TAG=v1.0.2 docker compose -f docker-compose.prod.yml up -d --no-deps \
  api-gateway ws-gateway user-service location-service \
  dispatch-service pricing-service payment-service
```

**Rollback:**

```bash
IMAGE_TAG=<old-tag> docker compose -f docker-compose.prod.yml up -d --force-recreate
```

### 1.9. GitHub Actions CI

File cấu hình: `.github/workflows/ci.yml` — **chỉ build / test / push image**, không auto-deploy.

| Job | Chức năng |
| :--- | :--- |
| `test` | `mvn -B verify` (unit + integration test) |
| `contracts` | Kiểm tra hợp đồng `docs/contracts` vs bản copy trong service |
| `images` | Build 7 Docker images → push GHCR (`ghcr.io/<owner>/ride-hailing-<service>:<sha>` + `:latest`) |
| `deploy` | ❌ Không có — VPS chủ động pull thủ công hoặc qua script |

---

## 2. Tổng quan về đề tài

**Tên đề tài:** Thiết kế và phát triển hệ thống Đặt xe & Giao hàng thời gian thực (mô hình Grab/Gojek) trên kiến trúc Microservices.

**Mô tả:** Hệ thống quản lý kết nối giữa **Khách hàng (Passenger/Customer)** và **Tài xế (Driver)**, cung cấp các năng lực cốt lõi:

- 📍 **Real-time GPS Tracking:** Định vị vị trí tài xế theo thời gian thực.
- 💰 **Dynamic / Surge Pricing:** Tính cước phí linh hoạt theo khoảng cách, thời gian và nhu cầu.
- 🧠 **Matching Engine:** Ghép nối chuyến xe thông minh với tài xế gần nhất.
- 💳 **Wallet & Payment:** Ví điện tử tài xế, trừ hoa hồng, thanh toán và settlement.

**Tính thực tế doanh nghiệp:**

- Xử lý hàng trăm ngàn tọa độ GPS gửi lên mỗi giây từ ứng dụng tài xế.
- Độ trễ cực thấp khi ghép nối tài xế gần nhất với khách hàng.
- Phân tách service giúp hệ thống chịu lỗi tốt: nếu Pricing/Khuyến mãi quá tải, hệ thống định vị tài xế vẫn hoạt động ổn định.

---

## 3. Phân tích kiến trúc Microservices

### 3.1. Danh sách các Microservices chính

| # | Service | Trách nhiệm | Database |
| :---: | :--- | :--- | :--- |
| 1 | **API Gateway** | Quản lý REST API, routing, xác thực JWT, rate limit | — |
| 2 | **WebSocket Gateway** | Kết nối WebSocket persistent 2 chiều với Driver App & Customer App | — |
| 3 | **User & Driver Profile Service** | Tài khoản khách hàng, hồ sơ tài xế, thông tin xe, bằng lái, trạng thái Online/Offline/Busy | PostgreSQL |
| 4 | **Location & Telemetry Service** | Nhận GPS stream (chu kỳ 3–5s/lần), lưu vị trí mới nhất, truy vấn không gian | Redis GEO |
| 5 | **Trip & Dispatching Service** | Nhận yêu cầu đặt xe → tìm tài xế gần nhất → gửi offer → quản lý State Machine | PostgreSQL |
| 6 | **Dynamic Pricing & Surge Service** | Tính giá theo khoảng cách, thời gian, hệ số surge theo geohash | Redis (cache bảng giá) |
| 7 | **Payment & Wallet Service** | Ví điện tử tài xế, trừ hoa hồng chuyến đi, thanh toán cho khách hàng | PostgreSQL |

### 3.2. Sơ đồ kiến trúc & Cơ chế giao tiếp

#### A. Sơ đồ tổng thể (dễ nhìn)

```mermaid
flowchart TB
    subgraph Clients["Ứng dụng Client"]
        Driver["📱 Driver App"]
        Customer["📱 Customer App / Web"]
    end

    subgraph Edge["Tầng Edge (VPS)"]
        Nginx["Nginx Reverse Proxy (TLS/SSL)<br/>/api/v1/* → :8000<br/>/ws/* → :8001"]
        APIGW["api-gateway :8000<br/>(REST Router + JWT Filter)"]
        WSGW["ws-gateway :8001<br/>(WebSocket + Redis Pub/Sub)"]
    end

    subgraph Core["Cụm 5 Microservices Nghiệp vụ (Mạng Docker nội bộ)"]
        UserSvc["user-service :8081"]
        LocSvc["location-service :8082"]
        DispSvc["dispatch-service :8083"]
        PriceSvc["pricing-service :8084"]
        PaySvc["payment-service :8085"]
    end

    subgraph Infra["Hạ tầng dữ liệu & Message Broker"]
        PG_User[("PostgreSQL<br/>user")]
        PG_Disp[("PostgreSQL<br/>dispatch")]
        PG_Pay[("PostgreSQL<br/>payment")]
        Redis[("Redis 7<br/>GEO + Pub/Sub + Lock + Cache")]
        Rabbit[("RabbitMQ<br/>Topic Exchange: events<br/>DLX: events.dlx")]
    end

    Driver -->|"HTTPS / WSS"| Nginx
    Customer -->|"HTTPS / WSS"| Nginx
    Nginx --> APIGW
    Nginx --> WSGW

    APIGW -->|"HTTP Internal<br/>X-Internal-Key"| UserSvc
    APIGW -->|"HTTP Internal"| LocSvc
    APIGW -->|"HTTP Internal"| DispSvc
    APIGW -->|"HTTP Internal"| PriceSvc
    APIGW -->|"HTTP Internal"| PaySvc

    WSGW <-->|"Pub/Sub broadcast<br/>giữa các instance"| Redis
    LocSvc -->|"GEOADD / GEOSEARCH"| Redis
    DispSvc -->|"GEOSEARCH + disp:lock"| Redis
    PriceSvc -->|"Cache bảng giá"| Redis

    UserSvc --- PG_User
    DispSvc --- PG_Disp
    PaySvc --- PG_Pay

    UserSvc -.->|"Outbox Worker"| Rabbit
    DispSvc -.->|"Outbox Worker"| Rabbit
    PaySvc -.->|"Outbox Worker"| Rabbit
    Rabbit -.->|"users.registered<br/>trips.offered<br/>trips.completed<br/>trips.cancelled"| WSGW
    Rabbit -.-> UserSvc
    Rabbit -.-> PaySvc
```

#### B. Sơ đồ luồng đặt xe & hoàn tất chuyến (Sequence Flow)

```mermaid
sequenceDiagram
    autonumber
    participant C as Customer App
    participant GW as API Gateway
    participant D as dispatch-service
    participant L as location-service
    participant P as pricing-service
    participant WS as ws-gateway
    participant Dr as Driver App
    participant MQ as RabbitMQ (events)
    participant Pay as payment-service
    participant U as user-service

    C->>GW: POST /api/v1/trips (điểm đón, điểm đến)
    GW->>D: Tạo chuyến (CREATED)
    D->>P: Lấy giá + hệ số Surge (geohash)
    P-->>D: Trả về cước phí dự kiến
    D->>D: Chuyển trạng thái MATCHING
    D->>L: GEOSEARCH bán kính 2km (tài xế rảnh)
    L-->>D: Danh sách driverId gần nhất
    D->>D: Atomic lock disp:lock:{driverId}
    D->>MQ: Publish trips.offered (Outbox)
    MQ-->>WS: Queue ws.offers
    WS-->>Dr: Gửi offer nhận chuyến
    Dr->>GW: POST /trips/{id}/accept
    GW->>D: ACCEPTED → PICKING_UP → IN_TRIP → COMPLETED
    D->>MQ: Publish trips.completed (Outbox)
    MQ-->>Pay: payment.trips.completed → Trừ ví KH, cộng ví tài xế (hoa hồng 20%)
    MQ-->>U: user.trips → Cập nhật lịch sử chuyến đi
```

#### C. Cơ chế giao tiếp giữa các Service

| Loại giao tiếp | Cơ chế | Chi tiết triển khai |
| :--- | :--- | :--- |
| **Client → Backend** | HTTPS REST + WSS | Đi qua Nginx, có SSL/TLS, `proxy_read_timeout 86400s` cho WS |
| **Service → Service (Sync)** | HTTP Internal | Header `X-Internal-Key`, timeout **500ms – 2s**, **không retry vô hạn** |
| **Truy vấn vị trí** | Redis GEO | `GEOADD`, `GEOSEARCH` qua Lua script, bán kính 2km, phản hồi **< 2ms** |
| **WebSocket HA** | Redis Pub/Sub | Broadcast tin nhắn giữa nhiều instance `ws-gateway` (profile `ha`) |
| **Event Bus (Async)** | RabbitMQ Topic + Outbox | Exchange `events`, DLX `events.dlx`, publisher confirms + `mandatory=true` |

**Chi tiết Event-Driven Architecture (RabbitMQ + Outbox Pattern):**

- **Outbox Pattern:** Mỗi service ghi event vào bảng `outbox` **cùng transaction DB**, sau đó `OutboxWorker` publish lên RabbitMQ. Chỉ đánh dấu `sent=true` sau khi broker ACK.
- **Consumer:** `@RabbitListener` bật `autoStartup=true`, **idempotent** (`INSERT ... ON CONFLICT DO NOTHING`), retry **3 lần** (exponential backoff), sau đó reject không requeue → **DLQ** (`events.dlx`).
- **Không dùng Redis Streams:** RabbitMQ đảm bảo **at-least-once delivery**; consumer bắt buộc idempotent.
- **Virtual Threads:** Đã bật (`spring.threads.virtual.enabled=true`) trong mọi `application.yml`.

**Bảng Routing Keys / Queues:**

| Routing Key (Exchange: `events`) | Queue tiêu thụ | Service xử lý |
| :--- | :--- | :--- |
| `users.registered` | `user.registered` | `user-service` |
| `users.registered` | `payment.users.registered` | `payment-service` |
| `trips.offered` | `ws.offers` | `ws-gateway` |
| `trips.completed` | `payment.trips.completed` | `payment-service` |
| `trips.completed` | `user.trips` | `user-service` |
| `trips.cancelled` | `payment.trips.cancelled` | `payment-service` |
| `trips.cancelled` | `user.trips` | `user-service` |

### 3.3. State Machine chuyến xe & Concurrency Control

```text
CREATED ──► MATCHING ──► ACCEPTED ──► PICKING_UP ──► IN_TRIP ──► COMPLETED
   │           │            │
   │           │            └──► CANCELLED
   │           └──► NO_DRIVER_FOUND
   └──► CANCELLED
```

- **Concurrency Control:** Khóa nguyên tử `disp:lock:{driverId}` trên Redis đảm bảo **không 2 khách hàng đặt cùng 1 tài xế** tại cùng thời điểm.
- **Spatial Indexing:** `location-service` lưu vị trí tài xế bằng Redis GEO (`loc:driver:{id}`), hỗ trợ `GEOSEARCH` bán kính 2km dưới 2ms.

---

## 4. Bảng đối chiếu: Yêu cầu / Đã làm / Khác biệt

### 4.1. Bảng đối chiếu R1 – R16

| Mã | Yêu cầu đề bài | Trạng thái | Giải pháp đã triển khai | Khác biệt & Lý do |
| :---: | :--- | :---: | :--- | :--- |
| **R1** | Real-time < 500ms | ✅ | WebSocket + Redis Pub/Sub | Đo thực tế qua `tools/evidence/latency_e2e.py` |
| **R2** | Matching Accuracy | ✅ | `MatchingService` + `disp:lock` | `match_accuracy.py` xác nhận tài xế gần nhất nhận offer trước |
| **R3** | 7 Microservices | ✅ | 7 service độc lập | Không module `common`; Maven Enforcer cấm cross-module dependency |
| **R4** | Customer Web App | ✅ | `web/index.html` (Leaflet) | Single file, no build, deploy qua Nginx `/var/www/ride` |
| **R5** | Redis GEOSEARCH < 2ms | ✅ | GEOSEARCH Lua script | Benchmark `bench_geo.py` (Redis local & qua HTTP) |
| **R6** | WS Failover 2 replica | ✅ | Profile `ha`, reconnect backoff | Test `failover_ws.ps1` đo thời gian reconnect |
| **R7** | State Machine | ✅ | `TripStatus` enum + transition | Có đầy đủ `CANCELLED`, `NO_DRIVER_FOUND` |
| **R8** | Surge Pricing | ✅ | Geohash grid, demand/supply | Đề ghi ngược supply/demand → code dùng `demand` = yêu cầu đặt xe, `supply` = tài xế rảnh |
| **R9** | PostGIS | ❌ | Chưa triển khai | Dùng **Redis GEO** cho real-time; PostGIS migration: **F3** |
| **R10** | OSRM | ❌ | Chưa tích hợp | Dùng **Haversine × 1.3** fallback; OSRM integration: **F4** |
| **R11** | Payment & Wallet | ✅ | `WalletService`, Settlement | Ví điện tử nội bộ, hoa hồng **20%** mặc định |
| **R12** | Outbox + RabbitMQ | ✅ | `OutboxWorker`, publisher confirm | DLX `events.dlx`, retry 3 lần + DLQ |
| **R13** | Internal API | ✅ | `X-Internal-Key`, timeout 500ms–2s | Không retry vô hạn |
| **R14** | CI/CD | ✅ | Test/contracts xanh, build image | Push image GHCR; deploy SSH: **F6** |
| **R15** | Load Test | ✅ | `tools/loadtest/drivers.py` | 100 driver ảo, đo latency |
| **R16** | Báo cáo & Demo | ✅ | `docs/BAO-CAO.md`, `docs/DEMO-SCRIPT.md` | **F7** |

### 4.2. Tóm tắt các khác biệt chính so với đề bài gốc

| Hạng mục | Đề bài gốc | Thực tế triển khai | Lý do / Ghi chú |
| :--- | :--- | :--- | :--- |
| **Message Broker** | Apache Kafka + Zookeeper | **RabbitMQ** (Topic Exchange `events` + DLX) | Gọn nhẹ, dễ vận hành trên VPS 8GB RAM, đủ đảm bảo at-least-once |
| **Trạng thái Busy** | Lưu ở `user-service` | Lưu ở **`location-service`** (`loc:driver:{id}`) | Tối ưu truy vấn không gian real-time trực tiếp trên Redis |
| **Supply / Demand** | Đề bài ghi ngược khái niệm | Code dùng **demand** = số yêu cầu đặt xe, **supply** = số tài xế rảnh | Đúng bản chất kinh tế học của Surge Pricing |
| **OSRM** | Tích hợp OSRM | Chưa — dùng **Haversine × 1.3** fallback | Chờ tích hợp ở **F4** |
| **PostGIS** | Bắt buộc | Chưa — dùng **Redis GEO** cho real-time | Chờ migration ở **F3** |
| **Thanh toán thẻ** | Có cổng thanh toán thẻ | Chưa — chỉ ví nội bộ | Giới hạn phạm vi demo |
| **High Availability** | Toàn bộ hệ thống | Chỉ **`ws-gateway`** có 2 replica (profile `ha`) | Tối ưu tài nguyên VPS |

---

## 5. Hướng dẫn triển khai lên Server VPS thực tế

### Step 1 — Chuẩn bị hạ tầng VPS

| Thông số | Yêu cầu tối thiểu |
| :--- | :--- |
| **HĐH** | Ubuntu 22.04 LTS |
| **CPU / RAM / Disk** | 4 vCPU / 8GB RAM / SSD 60GB |
| **Mạng** | IP tĩnh Public (Elastic IP), độ trễ thấp |
| **Domain** | Ví dụ: `ridehailing.duckdns.org` |

### Step 2 — Cài Docker và clone mã nguồn

```bash
ssh user@your-vps-ip

# Cài Docker + Docker Compose
curl -fsSL https://get.docker.com -o get-docker.sh
sudo sh get-docker.sh
sudo usermod -aG docker $USER
# Đăng xuất & đăng nhập lại để áp dụng group docker

# Clone repository
git clone https://github.com/GAMERMINHDAT/RideHailingLogistics.git
cd RideHailingLogistics
```

### Step 3 — Cấu hình secret (`.env`)

Tạo file `.env` trên VPS (không commit lên Git):

```bash
cat > .env << EOF
JWT_SECRET=$(openssl rand -base64 48)
INTERNAL_KEY=$(openssl rand -hex 32)
RABBITMQ_PASSWORD=$(openssl rand -hex 24)
POSTGRES_PASSWORD=$(openssl rand -hex 24)
USER_DB_PASSWORD=$(openssl rand -hex 24)
LOCATION_DB_PASSWORD=$(openssl rand -hex 24)
DISPATCH_DB_PASSWORD=$(openssl rand -hex 24)
PAYMENT_DB_PASSWORD=$(openssl rand -hex 24)
REDIS_PASSWORD=$(openssl rand -hex 24)
CORS_ALLOWED_ORIGINS=https://ridehailing.duckdns.org
IMAGE_TAG=latest
EOF
chmod 600 .env
```

> ⚠️ **Lưu ý:** Mật khẩu Postgres/Redis chỉ có tác dụng khi **volume còn trống** (lần khởi tạo đầu tiên). Nếu đổi sau khi đã init, cần `docker compose down -v` để áp dụng lại.

### Step 4 — Tạo thư mục web app (chạy 1 lần)

```bash
sudo mkdir -p /var/www/ride && sudo chown deploy:deploy /var/www/ride
```

### Step 5 — Khởi chạy hệ thống

```bash
docker compose --profile apps up -d --build

# Kiểm tra sức khỏe
curl http://localhost:8000/api/v1/health
curl http://localhost:8001/api/v1/health
docker compose ps
```

### Step 6 — Cấu hình Nginx Reverse Proxy cho WebSocket + Web App

Cấu hình tại `/etc/nginx/sites-available/ride-api`:

```nginx
server {
    server_name ridehailing.duckdns.org;

    # 1. Health check
    location /health {
        access_log off;
        return 200 "OK\n";
        add_header Content-Type text/plain;
    }

    # 2. REST API Gateway
    location /api/v1/ {
        proxy_pass http://127.0.0.1:8000;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 3. WebSocket Gateway (giữ kết nối lâu dài)
    location /ws/ {
        proxy_pass http://127.0.0.1:8001;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "Upgrade";
        proxy_set_header Host $host;
        proxy_read_timeout 86400s; # 24h không timeout
    }

    # 4. Customer Web App
    location / {
        root /var/www/ride;
        index index.html;
        try_files $uri $uri/ =404;
    }
}
```

```bash
sudo ln -s /etc/nginx/sites-available/ride-api /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

### Step 7 — Triển khai SSL & HTTPS với Certbot

```bash
sudo apt install certbot python3-certbot-nginx
sudo certbot --nginx -d ridehailing.duckdns.org
sudo certbot renew --dry-run
```

Sau bước này, WebSocket tự động nâng cấp lên **WSS** (`wss://ridehailing.duckdns.org/ws/`).

### Step 8 — Cập nhật dịch vụ (Rolling Update)

```bash
docker compose --profile apps up -d --no-deps --build user-service
docker compose ps
```

### Step 9 — Deploy tự động bằng script

```bash
# Sinh .env nếu thiếu → pull code → pull image GHCR → cập nhật lần lượt từng service
./scripts/deploy.sh
```

### Step 10 — Tự động hóa CI/CD (GitHub Actions → GHCR → VPS)

Pipeline `.github/workflows/ci.yml` chạy khi push nhánh `master`:

| Job | Thực thi |
| :--- | :--- |
| `test` | `mvn -B verify` |
| `contracts` | Kiểm tra hợp đồng `docs/contracts` |
| `images` | Build 7 image → push GHCR (`ghcr.io/<owner>/ride-hailing-<service>:<sha>` + `:latest`) |
| `deploy` | SSH VPS → `./scripts/deploy.sh <sha>` (rolling update + health check) |

> **Yêu cầu:** Thêm 5 secret GitHub (chi tiết tại `DEPLOY-GUIDE.md#1-prerequisites`).

---

## 6. Tiêu chí đánh giá & Yêu cầu bài làm

| # | Tiêu chí | Cách kiểm chứng | Kết quả kỳ vọng |
| :---: | :--- | :--- | :--- |
| 1 | **Real-time Performance** | `tools/evidence/latency_e2e.py` | Vị trí cập nhật liên tục trên bản đồ, độ trễ **< 500ms** |
| 2 | **Matching Accuracy** | `tools/loadtest/match_accuracy.py` | Offer gửi đúng tài xế đang rảnh & gần nhất |
| 3 | **Triển khai VPS thực tế** | `curl https://ridehailing.duckdns.org/api/v1/health` + WSS từ trình duyệt | Kết nối SSL/WSS từ mạng ngoài thành công |
| 4 | **Demo & Chịu tải** | `tools/loadtest/` + `web/index.html` | 100 tài xế ảo gửi GPS liên tục; đặt xe từ web thực tế → tài xế ảo nhận chuyến |

### Script hỗ trợ kiểm chứng nhanh

```powershell
# 1. Đo latency end-to-end
python tools\evidence\latency_e2e.py

# 2. Đo độ chính xác matching
python tools\loadtest\match_accuracy.py

# 3. Benchmark Redis GEO (< 2ms)
python tools\loadtest\bench_geo.py

# 4. Test failover WebSocket (2 replica)
.\tools\evidence\failover_ws.ps1
```

---

## 📚 Tài liệu & Công nghệ sử dụng

### Tài liệu liên quan

- [`docs/BAO-CAO.md`](docs/BAO-CAO.md) — Báo cáo chi tiết đồ án
- [`docs/DEMO-SCRIPT.md`](docs/DEMO-SCRIPT.md) — Kịch bản demo
- [`DEPLOY-GUIDE.md`](DEPLOY-GUIDE.md) — Hướng dẫn deploy chi tiết
- [`docs/contracts/`](docs/contracts/) — Hợp đồng API/Event giữa các service

### Công nghệ sử dụng

| Lớp | Công nghệ |
| :--- | :--- |
| **Ngôn ngữ & Runtime** | Java 21 (Virtual Threads) |
| **Framework** | Spring Boot 3.x, Spring WebSocket, Spring AMQP |
| **Build & Kiểm soát** | Maven 3.9+, Maven Enforcer (cấm cross-module dependency) |
| **Cơ sở dữ liệu** | PostgreSQL 16, Redis 7 (GEO + Pub/Sub + Atomic Lock) |
| **Message Broker** | RabbitMQ (Topic Exchange `events` + DLX `events.dlx` + Outbox Pattern) |
| **Reverse Proxy & SSL** | Nginx (HTTP + WebSocket Upgrade + TLS), Certbot |
| **Container & CI/CD** | Docker, Docker Compose (`apps`, `ha`), GitHub Actions, GHCR |
| **Testing** | JUnit 5, Testcontainers, REST Assured |
| **Frontend Demo** | HTML + Leaflet (single file) |
| **Load Test** | Python (`websockets`, `httpx`) |

---

## 📄 License

Đồ án môn học — **RideHailingLogistics**.
