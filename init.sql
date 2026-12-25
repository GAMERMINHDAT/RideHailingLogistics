-- =============================================================================
-- Ride-Hailing & Logistics System - Database Init Script
-- Bao gồm: Auth (Gmail/Username/Password + OTP), Trip/Delivery, Payment, Refund
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. USERS: Hỗ trợ đăng ký Gmail + username/password, xác thực email, Google OAuth
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
                                     id BIGSERIAL PRIMARY KEY,
                                     full_name VARCHAR(100),
                                     phone VARCHAR(20) UNIQUE,
                                     email VARCHAR(100) UNIQUE,
                                     username VARCHAR(100) UNIQUE,
                                     password_hash VARCHAR(255),                     -- NULL nếu chỉ đăng nhập Google
                                     google_id VARCHAR(255) UNIQUE,                  -- Google OAuth2 sub
                                     role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',   -- CUSTOMER, DRIVER, ADMIN
                                     email_verified BOOLEAN NOT NULL DEFAULT FALSE,
                                     auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL', -- LOCAL, GOOGLE
                                     status VARCHAR(20) NOT NULL DEFAULT 'PENDING_VERIFY', -- PENDING_VERIFY, ACTIVE, LOCKED
                                     created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                     updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Tương thích ngược nếu bảng users đã tồn tại từ volume cũ
ALTER TABLE users ALTER COLUMN phone DROP NOT NULL;
ALTER TABLE users ALTER COLUMN full_name DROP NOT NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS username VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS google_id VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL';
ALTER TABLE users ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'PENDING_VERIFY';
ALTER TABLE users ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username ON users(username) WHERE username IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email ON users(email) WHERE email IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_google_id ON users(google_id) WHERE google_id IS NOT NULL;

-- Seed users (mật khẩu mẫu cho tất cả user bên dưới là: 123456)
INSERT INTO users (id, full_name, phone, email, username, password_hash, role, email_verified, auth_provider, status) VALUES
                                                                                                                          (1, 'Nguyen Van An',   '0901000001', 'an@example.com',    'an',    '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (2, 'Tran Thi Binh',   '0901000002', 'binh@example.com',  'binh',  '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (3, 'Le Van Cuong',    '0901000003', 'cuong@example.com', 'cuong', '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (4, 'Pham Thi Dung',   '0901000004', 'dung@example.com',  'dung',  '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (5, 'Hoang Van Em',    '0901000005', 'em@example.com',    'em',    '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (6, 'Vu Thi Giang',    '0901000006', 'giang@example.com', 'giang', '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE'),
                                                                                                                          (7, 'Dang Van Hung',   '0901000007', 'hung@example.com',  'hung',  '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', 'CUSTOMER', TRUE, 'LOCAL', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

-- Backfill dữ liệu mới cho các row seed cũ nếu trước đó bị NULL
UPDATE users SET username = 'an',    password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 1 AND username IS NULL;
UPDATE users SET username = 'binh',  password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 2 AND username IS NULL;
UPDATE users SET username = 'cuong', password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 3 AND username IS NULL;
UPDATE users SET username = 'dung',  password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 4 AND username IS NULL;
UPDATE users SET username = 'em',    password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 5 AND username IS NULL;
UPDATE users SET username = 'giang', password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 6 AND username IS NULL;
UPDATE users SET username = 'hung',  password_hash = '$2a$10$EblZqNptyYvcLm/VwDCVAuBjzZOI7khzdyGPBr08PpIi0na624b8.', email_verified = TRUE, auth_provider = 'LOCAL', status = 'ACTIVE' WHERE id = 7 AND username IS NULL;

-- -----------------------------------------------------------------------------
-- 2. EMAIL VERIFICATIONS: Lưu OTP xác thực đăng ký & OTP thanh toán
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS email_verifications (
                                                   id BIGSERIAL PRIMARY KEY,
                                                   email VARCHAR(100) NOT NULL,
                                                   code VARCHAR(10) NOT NULL,
                                                   type VARCHAR(30) NOT NULL DEFAULT 'REGISTER', -- REGISTER, PAYMENT_OTP, LOGIN_OTP
                                                   expires_at TIMESTAMP NOT NULL,
                                                   used BOOLEAN NOT NULL DEFAULT FALSE,
                                                   created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_email_verifications_lookup
    ON email_verifications(email, code, used);

-- -----------------------------------------------------------------------------
-- 3. DRIVERS: Giữ nguyên cấu trúc hiện tại
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS drivers (
                                       id BIGSERIAL PRIMARY KEY,
                                       full_name VARCHAR(100) NOT NULL,
                                       phone VARCHAR(20) UNIQUE NOT NULL,
                                       license_plate VARCHAR(20),
                                       vehicle_model VARCHAR(100),
                                       status VARCHAR(20) NOT NULL DEFAULT 'OFFLINE',
                                       current_lat DOUBLE PRECISION,
                                       current_lng DOUBLE PRECISION
);

INSERT INTO drivers (id, full_name, phone, license_plate, vehicle_model, status, current_lat, current_lng) VALUES
                                                                                                               (1, 'Tai Xe 001', '0911000001', '29A-111.11', 'Toyota Vios',        'ONLINE',  21.0285, 105.8542),
                                                                                                               (2, 'Tai Xe 002', '0911000002', '29A-222.22', 'Honda City',         'ONLINE',  21.0295, 105.8552),
                                                                                                               (3, 'Tai Xe 003', '0911000003', '29A-333.33', 'Hyundai Accent',     'ONLINE',  21.0275, 105.8532),
                                                                                                               (4, 'Tai Xe 004', '0911000004', '29A-444.44', 'Kia Morning',        'BUSY',    21.0300, 105.8560),
                                                                                                               (5, 'Tai Xe 005', '0911000005', '29A-555.55', 'Mazda 2',            'ONLINE',  21.0260, 105.8520),
                                                                                                               (6, 'Tai Xe 006', '0911000006', '29A-666.66', 'Mitsubishi Attrage', 'OFFLINE', 21.0310, 105.8570),
                                                                                                               (7, 'Tai Xe 007', '0911000007', '29A-777.77', 'Suzuki Swift',       'ONLINE',  21.0250, 105.8510)
ON CONFLICT (id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 4. TRIPS: Bổ sung loại chuyến (RIDE/DELIVERY), trạng thái thanh toán, lý do hủy
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS trips (
                                     id VARCHAR(50) PRIMARY KEY,
                                     customer_id BIGINT NOT NULL,
                                     driver_id BIGINT,
                                     trip_type VARCHAR(20) NOT NULL DEFAULT 'RIDE',      -- RIDE, DELIVERY
                                     pickup_address TEXT,
                                     pickup_lat DOUBLE PRECISION NOT NULL,
                                     pickup_lng DOUBLE PRECISION NOT NULL,
                                     dropoff_address TEXT,
                                     dropoff_lat DOUBLE PRECISION NOT NULL,
                                     dropoff_lng DOUBLE PRECISION NOT NULL,
                                     status VARCHAR(30) NOT NULL,                        -- CREATED, PENDING_PAYMENT, PAID, MATCHING, ACCEPTED, PICKING_UP, IN_TRIP, COMPLETED, CANCELLED, NO_DRIVER_FOUND
                                     payment_method VARCHAR(20),                         -- CASH, ONLINE
                                     payment_provider VARCHAR(30),                       -- VNPAY, ZALOPAY, MBBANK, ...
                                     payment_status VARCHAR(30) NOT NULL DEFAULT 'UNPAID', -- UNPAID, PENDING_OTP, PAID, FAILED, REFUNDED
                                     cancel_reason VARCHAR(100),                         -- PAYMENT_TIMEOUT, USER_CANCELLED, NO_DRIVER, ...
                                     distance_km DOUBLE PRECISION,
                                     estimated_fare DOUBLE PRECISION,
                                     surge_multiplier DOUBLE PRECISION,
                                     final_fare DOUBLE PRECISION,
                                     payment_expires_at TIMESTAMP,                       -- Hạn chót thanh toán (VD: +5 phút)
                                     created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                     updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE trips ADD COLUMN IF NOT EXISTS trip_type VARCHAR(20) NOT NULL DEFAULT 'RIDE';
ALTER TABLE trips ADD COLUMN IF NOT EXISTS pickup_address TEXT;
ALTER TABLE trips ADD COLUMN IF NOT EXISTS dropoff_address TEXT;
ALTER TABLE trips ADD COLUMN IF NOT EXISTS payment_method VARCHAR(20);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS payment_provider VARCHAR(30);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS payment_status VARCHAR(30) NOT NULL DEFAULT 'UNPAID';
ALTER TABLE trips ADD COLUMN IF NOT EXISTS cancel_reason VARCHAR(100);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS payment_expires_at TIMESTAMP;

INSERT INTO trips (
    id, customer_id, driver_id, trip_type,
    pickup_lat, pickup_lng, dropoff_lat, dropoff_lng,
    status, payment_method, payment_provider, payment_status,
    distance_km, estimated_fare, surge_multiplier, final_fare
) VALUES
      ('TRIP-0001', 1, 1, 'RIDE',     21.0285, 105.8542, 21.0350, 105.8600, 'COMPLETED',       'ONLINE', 'VNPAY',  'PAID',     1.20, 20000.0, 1.00, 20000.0),
      ('TRIP-0002', 2, 2, 'RIDE',     21.0295, 105.8552, 21.0360, 105.8610, 'ACCEPTED',        'ONLINE', 'ZALOPAY', 'PAID',     1.40, 25000.0, 1.20, NULL),
      ('TRIP-0003', 3, 3, 'DELIVERY', 21.0275, 105.8532, 21.0340, 105.8590, 'PICKING_UP',      'CASH',   NULL,      'PAID',     1.10, 22000.0, 1.10, NULL),
      ('TRIP-0004', 4, 4, 'RIDE',     21.0300, 105.8560, 21.0370, 105.8620, 'IN_TRIP',         'CASH',   NULL,      'PAID',     1.50, 30000.0, 1.50, NULL),
      ('TRIP-0005', 5, 5, 'RIDE',     21.0260, 105.8520, 21.0330, 105.8580, 'CANCELLED',       'ONLINE', 'MBBANK',  'REFUNDED', 0.90, 18000.0, 1.00, NULL),
      ('TRIP-0006', 6, 6, 'RIDE',     21.0310, 105.8570, 21.0380, 105.8630, 'PENDING_PAYMENT', 'ONLINE', 'VNPAY',   'PENDING_OTP', 1.30, 24000.0, 1.00, NULL),
      ('TRIP-0007', 7, 7, 'DELIVERY', 21.0250, 105.8510, 21.0320, 105.8570, 'MATCHING',        'ONLINE', 'ZALOPAY', 'PAID',     1.60, 32000.0, 1.30, NULL)
ON CONFLICT (id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 5. PAYMENTS: Giao dịch thanh toán (Online OTP / Tiền mặt)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS payments (
                                        id BIGSERIAL PRIMARY KEY,
                                        trip_id VARCHAR(50) NOT NULL,
                                        customer_id BIGINT NOT NULL,
                                        amount DOUBLE PRECISION NOT NULL,
                                        method VARCHAR(20) NOT NULL,                        -- CASH, ONLINE
                                        provider VARCHAR(30),                               -- VNPAY, ZALOPAY, MBBANK
                                        status VARCHAR(30) NOT NULL DEFAULT 'PENDING',      -- PENDING, OTP_SENT, PAID, FAILED, EXPIRED, REFUNDED
                                        otp_hash VARCHAR(255),
                                        otp_expires_at TIMESTAMP,
                                        gateway_txn_id VARCHAR(100),
                                        paid_at TIMESTAMP,
                                        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                        updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payments_trip ON payments(trip_id);
CREATE INDEX IF NOT EXISTS idx_payments_status ON payments(status);

INSERT INTO payments (id, trip_id, customer_id, amount, method, provider, status, gateway_txn_id, paid_at) VALUES
                                                                                                               (1, 'TRIP-0001', 1, 20000.0, 'ONLINE', 'VNPAY',  'PAID',     'TXN-0001', CURRENT_TIMESTAMP),
                                                                                                               (2, 'TRIP-0002', 2, 25000.0, 'ONLINE', 'ZALOPAY', 'PAID',     'TXN-0002', CURRENT_TIMESTAMP),
                                                                                                               (3, 'TRIP-0003', 3, 22000.0, 'CASH',   NULL,      'PAID',     'CASH-0003', CURRENT_TIMESTAMP),
                                                                                                               (4, 'TRIP-0005', 5, 18000.0, 'ONLINE', 'MBBANK',  'REFUNDED', 'TXN-0005', CURRENT_TIMESTAMP),
                                                                                                               (5, 'TRIP-0006', 6, 24000.0, 'ONLINE', 'VNPAY',   'OTP_SENT', NULL,       NULL)
ON CONFLICT (id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 6. REFUNDS: Hoàn tiền khi hủy chuyến / không có tài xế / lỗi thanh toán
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS refunds (
                                       id BIGSERIAL PRIMARY KEY,
                                       payment_id BIGINT NOT NULL REFERENCES payments(id),
                                       trip_id VARCHAR(50) NOT NULL,
                                       amount DOUBLE PRECISION NOT NULL,
                                       reason VARCHAR(50) NOT NULL,                        -- PAYMENT_TIMEOUT, TRIP_CANCELLED, NO_DRIVER, SYSTEM_ERROR
                                       status VARCHAR(20) NOT NULL DEFAULT 'PENDING',      -- PENDING, COMPLETED, FAILED
                                       gateway_refund_id VARCHAR(100),
                                       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                       completed_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_refunds_trip ON refunds(trip_id);
CREATE INDEX IF NOT EXISTS idx_refunds_payment ON refunds(payment_id);

INSERT INTO refunds (id, payment_id, trip_id, amount, reason, status, gateway_refund_id, completed_at) VALUES
    (1, 4, 'TRIP-0005', 18000.0, 'TRIP_CANCELLED', 'COMPLETED', 'RFD-0005', CURRENT_TIMESTAMP)
ON CONFLICT (id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 7. WALLETS & WALLET TRANSACTIONS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS wallets (
                                       id BIGSERIAL PRIMARY KEY,
                                       owner_id BIGINT NOT NULL,
                                       owner_type VARCHAR(20) NOT NULL,                    -- CUSTOMER, DRIVER, PLATFORM
                                       balance DOUBLE PRECISION NOT NULL DEFAULT 0,
                                       UNIQUE(owner_id, owner_type)
);

INSERT INTO wallets (id, owner_id, owner_type, balance) VALUES
                                                            (1, 1, 'CUSTOMER',  500000.0),
                                                            (2, 2, 'CUSTOMER',  700000.0),
                                                            (3, 3, 'CUSTOMER',  900000.0),
                                                            (4, 4, 'CUSTOMER', 1100000.0),
                                                            (5, 1, 'DRIVER',   200000.0),
                                                            (6, 2, 'DRIVER',   250000.0),
                                                            (7, 3, 'DRIVER',   300000.0)
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS wallet_transactions (
                                                   id BIGSERIAL PRIMARY KEY,
                                                   wallet_id BIGINT NOT NULL,
                                                   trip_id VARCHAR(50),
                                                   amount DOUBLE PRECISION NOT NULL,
                                                   type VARCHAR(30) NOT NULL,                          -- CUSTOMER_PAYMENT, DRIVER_EARNING, PLATFORM_COMMISSION, TOPUP, REFUND, ONLINE_PAYMENT
                                                   description TEXT,
                                                   created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE wallet_transactions ADD COLUMN IF NOT EXISTS description TEXT;

INSERT INTO wallet_transactions (id, wallet_id, trip_id, amount, type, description) VALUES
                                                                                        (1, 1, 'TRIP-0001', -20000.0, 'ONLINE_PAYMENT',      'Thanh toan VNPAY cho TRIP-0001'),
                                                                                        (2, 5, 'TRIP-0001',  16000.0, 'DRIVER_EARNING',      'Thu nhap tai xe TRIP-0001'),
                                                                                        (3, 5, 'TRIP-0001',  -4000.0, 'PLATFORM_COMMISSION', 'Hoa hong 20% TRIP-0001'),
                                                                                        (4, 2, 'TRIP-0002', -25000.0, 'ONLINE_PAYMENT',      'Thanh toan ZaloPay cho TRIP-0002'),
                                                                                        (5, 6, 'TRIP-0002',  20000.0, 'DRIVER_EARNING',      'Thu nhap tai xe TRIP-0002'),
                                                                                        (6, 3, 'TRIP-0003', 100000.0, 'TOPUP',               'Nap tien vi'),
                                                                                        (7, 7, 'TRIP-0004', -15000.0, 'REFUND',              'Hoan tien mau')
ON CONFLICT (id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 8. OUTBOX EVENTS: Phục vụ Outbox Pattern + RabbitMQ
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS outbox_events (
                                             id BIGSERIAL PRIMARY KEY,
                                             aggregate_type VARCHAR(50) NOT NULL,                -- TRIP, PAYMENT, USER
                                             aggregate_id VARCHAR(50) NOT NULL,
                                             event_type VARCHAR(100) NOT NULL,                   -- TripCompletedEvent, PaymentCompletedEvent, ...
                                             routing_key VARCHAR(100) NOT NULL,                  -- trips.completed, payment.completed, ...
                                             payload JSONB NOT NULL,
                                             sent BOOLEAN NOT NULL DEFAULT FALSE,
                                             created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                             sent_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_outbox_unsent ON outbox_events(sent) WHERE sent = FALSE;

-- -----------------------------------------------------------------------------
-- 9. RESET SEQUENCES (tránh lỗi duplicate key khi insert tiếp)
-- -----------------------------------------------------------------------------
SELECT setval(pg_get_serial_sequence('users', 'id'), COALESCE((SELECT MAX(id) FROM users), 1), true);
SELECT setval(pg_get_serial_sequence('drivers', 'id'), COALESCE((SELECT MAX(id) FROM drivers), 1), true);
SELECT setval(pg_get_serial_sequence('wallets', 'id'), COALESCE((SELECT MAX(id) FROM wallets), 1), true);
SELECT setval(pg_get_serial_sequence('wallet_transactions', 'id'), COALESCE((SELECT MAX(id) FROM wallet_transactions), 1), true);
SELECT setval(pg_get_serial_sequence('email_verifications', 'id'), COALESCE((SELECT MAX(id) FROM email_verifications), 1), true);
SELECT setval(pg_get_serial_sequence('payments', 'id'), COALESCE((SELECT MAX(id) FROM payments), 1), true);
SELECT setval(pg_get_serial_sequence('refunds', 'id'), COALESCE((SELECT MAX(id) FROM refunds), 1), true);
SELECT setval(pg_get_serial_sequence('outbox_events', 'id'), COALESCE((SELECT MAX(id) FROM outbox_events), 1), true);

-- -----------------------------------------------------------------------------
-- 10. KIỂM TRA NHANH
-- -----------------------------------------------------------------------------
SELECT * FROM users ORDER BY id;
SELECT * FROM drivers ORDER BY id;
SELECT * FROM trips ORDER BY created_at DESC;
SELECT * FROM payments ORDER BY id;
SELECT * FROM refunds ORDER BY id;
SELECT * FROM wallets ORDER BY id;
SELECT * FROM wallet_transactions ORDER BY id DESC;