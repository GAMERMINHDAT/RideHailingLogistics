package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.dto.payment.*;
import com.ridehailing.ridehailinglogistics.entity.*;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final TripRepository tripRepo;
    private final PaymentRepository paymentRepo;
    private final RefundRepository refundRepo;
    private final UserRepository userRepo;
    private final WalletRepository walletRepo;
    private final WalletTransactionRepository walletTxRepo;
    private final StringRedisTemplate redis;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final OutboxService outboxService;
    private final DispatchService dispatchService;
    private final RefundService refundService;

    @Value("${app.otp.payment-expiration-minutes:2}")
    private int paymentOtpExpirationMinutes;

    @Value("${app.otp.max-attempts:5}")
    private int maxOtpAttempts;

    @Value("${app.payment.commission-rate:0.20}")
    private double commissionRate;

    @Transactional
    public PaymentVerifyResponse confirmCash(CashPaymentRequest req) {
        Trip trip = tripRepo.findById(req.getTripId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến"));
        ensureTripPayable(trip);

        trip.setPaymentMethod("CASH");
        trip.setPaymentProvider(null);
        trip.setPaymentStatus("PAID");
        trip.setStatus("MATCHING");
        tripRepo.save(trip);

        Payment payment = Payment.builder()
                .tripId(trip.getId())
                .customerId(trip.getCustomerId())
                .amount(trip.getEstimatedFare())
                .method("CASH")
                .status("PAID")
                .gatewayTxnId("CASH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .paidAt(LocalDateTime.now())
                .build();
        paymentRepo.save(payment);

        redis.delete("trip:pay:timeout:" + trip.getId());

        outboxService.saveEvent("PAYMENT", payment.getId().toString(),
                "PaymentCashConfirmedEvent", "events:payment.cash.confirmed",
                Map.of("tripId", trip.getId(), "paymentId", payment.getId(), "amount", payment.getAmount()));

        dispatchService.dispatchAfterCommit(trip.getId());

        return PaymentVerifyResponse.builder()
                .paymentId(payment.getId())
                .tripId(trip.getId())
                .status(payment.getStatus())
                .tripStatus(trip.getStatus())
                .gatewayTxnId(payment.getGatewayTxnId())
                .build();
    }

    @Transactional
    public OnlinePaymentInitResponse initiateOnline(OnlinePaymentInitRequest req) {
        Trip trip = tripRepo.findById(req.getTripId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến"));
        ensureTripPayable(trip);

        User customer = userRepo.findById(trip.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        if (customer.getEmail() == null || customer.getEmail().isBlank()) {
            throw new BadRequestException("Tài khoản chưa có Gmail để nhận OTP");
        }

        String otp = String.format("%06d", new SecureRandom().nextInt(999999));
        Payment payment = Payment.builder()
                .tripId(trip.getId())
                .customerId(trip.getCustomerId())
                .amount(trip.getEstimatedFare())
                .method("ONLINE")
                .provider(req.getProvider().toUpperCase())
                .status("OTP_SENT")
                .otpHash(passwordEncoder.encode(otp))
                .otpExpiresAt(LocalDateTime.now().plusMinutes(paymentOtpExpirationMinutes))
                .build();
        paymentRepo.save(payment);

        trip.setPaymentMethod("ONLINE");
        trip.setPaymentProvider(req.getProvider().toUpperCase());
        trip.setPaymentStatus("PENDING_OTP");
        tripRepo.save(trip);

        redis.opsForValue().set("pay:otp:" + payment.getId(), otp,
                Duration.ofMinutes(paymentOtpExpirationMinutes));
        redis.delete("pay:otp:attempts:" + payment.getId());

        mailService.sendPaymentOtp(customer.getEmail(), trip.getId(),
                req.getProvider().toUpperCase(), payment.getAmount(), otp);

        return OnlinePaymentInitResponse.builder()
                .paymentId(payment.getId())
                .provider(req.getProvider().toUpperCase())
                .amount(payment.getAmount())
                .message("Mã OTP đã được gửi về Gmail " + customer.getEmail())
                .build();
    }

    @Transactional
    public PaymentVerifyResponse verifyOtp(VerifyOtpRequest req) {
        Payment payment = paymentRepo.findById(req.getPaymentId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        Trip trip = tripRepo.findById(payment.getTripId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến"));

        if (!"OTP_SENT".equals(payment.getStatus())) {
            throw new BadRequestException("Giao dịch không ở trạng thái chờ OTP");
        }
        if (trip.getPaymentExpiresAt() != null && trip.getPaymentExpiresAt().isBefore(LocalDateTime.now())) {
            failPaymentAndCancelTrip(payment, trip, "PAYMENT_TIMEOUT");
            throw new BadRequestException("Đã quá thời gian thanh toán chuyến. Chuyến đã bị hủy, vui lòng đặt lại.");
        }
        if (payment.getOtpExpiresAt() == null || payment.getOtpExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Mã xác thực đã hết hạn (quá 2 phút). Vui lòng bấm 'Lấy lại mã xác thực'.");
        }

        int attempts = incrementAttempts(payment.getId());
        if (attempts > maxOtpAttempts) {
            failPaymentAndCancelTrip(payment, trip, "OTP_MAX_ATTEMPTS");
            throw new BadRequestException("Nhập sai OTP quá số lần cho phép, chuyến đã bị hủy. Vui lòng đặt lại.");
        }

        String storedOtp = redis.opsForValue().get("pay:otp:" + payment.getId());
        boolean valid = storedOtp != null
                ? storedOtp.equals(req.getOtp())
                : passwordEncoder.matches(req.getOtp(), payment.getOtpHash());

        if (!valid) {
            throw new BadRequestException("Mã OTP không đúng");
        }

        payment.setStatus("PAID");
        payment.setPaidAt(LocalDateTime.now());
        payment.setGatewayTxnId(payment.getProvider() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        payment.setOtpHash(null);
        paymentRepo.save(payment);

        trip.setPaymentStatus("PAID");
        trip.setStatus("MATCHING");
        tripRepo.save(trip);

        redis.delete("pay:otp:" + payment.getId());
        redis.delete("pay:otp:attempts:" + payment.getId());
        redis.delete("trip:pay:timeout:" + trip.getId());

        walletRepo.findByOwnerIdAndOwnerType(trip.getCustomerId(), "CUSTOMER").ifPresent(w -> {
            WalletTransaction tx = WalletTransaction.builder()
                    .walletId(w.getId())
                    .tripId(trip.getId())
                    .amount(-payment.getAmount())
                    .type("ONLINE_PAYMENT")
                    .description("Thanh toán " + payment.getProvider() + " cho " + trip.getId())
                    .build();
            walletTxRepo.save(tx);
        });

        outboxService.saveEvent("PAYMENT", payment.getId().toString(),
                "PaymentCompletedEvent", "events:payment.completed",
                Map.of("tripId", trip.getId(), "paymentId", payment.getId(),
                        "amount", payment.getAmount(), "provider", payment.getProvider()));

        dispatchService.dispatchAfterCommit(trip.getId());

        return PaymentVerifyResponse.builder()
                .paymentId(payment.getId())
                .tripId(trip.getId())
                .status(payment.getStatus())
                .tripStatus(trip.getStatus())
                .gatewayTxnId(payment.getGatewayTxnId())
                .build();
    }

    @Transactional
    public OnlinePaymentInitResponse resendPaymentOtp(Long paymentId) {
        Payment payment = paymentRepo.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (!"ONLINE".equalsIgnoreCase(payment.getMethod()) || !"OTP_SENT".equals(payment.getStatus())) {
            throw new BadRequestException("Giao dịch không ở trạng thái chờ xác thực OTP");
        }
        Trip trip = tripRepo.findById(payment.getTripId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến"));
        ensureTripPayable(trip);

        User customer = userRepo.findById(payment.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        if (customer.getEmail() == null || customer.getEmail().isBlank()) {
            throw new BadRequestException("Tài khoản chưa có Gmail để nhận OTP");
        }

        String newOtp = String.format("%06d", new SecureRandom().nextInt(999999));
        payment.setOtpHash(passwordEncoder.encode(newOtp));
        payment.setOtpExpiresAt(LocalDateTime.now().plusMinutes(paymentOtpExpirationMinutes));
        paymentRepo.save(payment);

        redis.opsForValue().set("pay:otp:" + payment.getId(), newOtp,
                Duration.ofMinutes(paymentOtpExpirationMinutes));
        redis.delete("pay:otp:attempts:" + payment.getId());

        mailService.sendPaymentOtp(customer.getEmail(), trip.getId(),
                payment.getProvider(), payment.getAmount(), newOtp);

        return OnlinePaymentInitResponse.builder()
                .paymentId(payment.getId())
                .provider(payment.getProvider())
                .amount(payment.getAmount())
                .message("Đã gửi lại mã OTP mới (hiệu lực 2 phút) về Gmail " + customer.getEmail())
                .build();
    }

    @Transactional
    public Refund refundTrip(String tripId, String reason) {
        return refundService.refundTrip(tripId, reason);
    }

    private void ensureTripPayable(Trip trip) {
        if (!"PENDING_PAYMENT".equals(trip.getStatus())) {
            throw new BadRequestException("Chuyến không ở trạng thái chờ thanh toán");
        }
        if (trip.getPaymentExpiresAt() != null && trip.getPaymentExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Đã quá thời gian thanh toán, vui lòng đặt lại chuyến mới");
        }
    }

    private int incrementAttempts(Long paymentId) {
        String key = "pay:otp:attempts:" + paymentId;
        Long val = redis.opsForValue().increment(key);
        if (val != null && val == 1L) {
            redis.expire(key, Duration.ofMinutes(paymentOtpExpirationMinutes));
        }
        return val != null ? val.intValue() : 1;
    }

    private void failPaymentAndCancelTrip(Payment payment, Trip trip, String reason) {
        payment.setStatus("FAILED");
        paymentRepo.save(payment);

        trip.setStatus("CANCELLED");
        trip.setPaymentStatus("FAILED");
        trip.setCancelReason(reason);
        tripRepo.save(trip);

        redis.delete("pay:otp:" + payment.getId());
        redis.delete("pay:otp:attempts:" + payment.getId());
        redis.delete("trip:pay:timeout:" + trip.getId());
    }

    // Thanh toán chuyến bằng Ví điện tử ảo
    @Transactional
    public PaymentVerifyResponse payTripWithWallet(String tripId) {
        Trip trip = tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến"));
        ensureTripPayable(trip);

        Wallet wallet = walletRepo.findByOwnerIdAndOwnerType(trip.getCustomerId(), "CUSTOMER")
                .orElseThrow(() -> new BadRequestException("Khách hàng chưa có ví điện tử"));
        double fare = trip.getEstimatedFare();
        if (wallet.getBalance() < fare) {
            throw new BadRequestException("Số dư ví không đủ để thanh toán (" +
                    String.format("%,.0f", wallet.getBalance()) + " / " + String.format("%,.0f", fare) + " VND)");
        }

        // Trừ tiền ví
        wallet.setBalance(wallet.getBalance() - fare);
        walletRepo.save(wallet);

        WalletTransaction tx = WalletTransaction.builder()
                .walletId(wallet.getId())
                .tripId(trip.getId())
                .amount(-fare)
                .type("WALLET_PAYMENT")
                .description("Thanh toán chuyến " + trip.getId() + " bằng ví ảo")
                .build();
        walletTxRepo.save(tx);

        trip.setPaymentMethod("WALLET");
        trip.setPaymentProvider("WALLET");
        trip.setPaymentStatus("PAID");
        trip.setStatus("MATCHING");
        tripRepo.save(trip);

        Payment payment = Payment.builder()
                .tripId(trip.getId())
                .customerId(trip.getCustomerId())
                .amount(fare)
                .method("WALLET")
                .provider("WALLET")
                .status("PAID")
                .gatewayTxnId("WALLET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .paidAt(LocalDateTime.now())
                .build();
        paymentRepo.save(payment);

        redis.delete("trip:pay:timeout:" + trip.getId());

        outboxService.saveEvent("PAYMENT", payment.getId().toString(),
                "PaymentCompletedEvent", "events:payment.completed",
                Map.of("tripId", trip.getId(), "paymentId", payment.getId(),
                        "amount", fare, "provider", "WALLET"));

        dispatchService.dispatchAfterCommit(trip.getId());

        return PaymentVerifyResponse.builder()
                .paymentId(payment.getId())
                .tripId(trip.getId())
                .status(payment.getStatus())
                .tripStatus(trip.getStatus())
                .gatewayTxnId(payment.getGatewayTxnId())
                .build();
    }
}