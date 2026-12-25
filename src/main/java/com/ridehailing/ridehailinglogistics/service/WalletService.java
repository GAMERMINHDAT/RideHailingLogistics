package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.dto.wallet.*;
import com.ridehailing.ridehailinglogistics.entity.User;
import com.ridehailing.ridehailinglogistics.entity.Wallet;
import com.ridehailing.ridehailinglogistics.entity.WalletTransaction;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.repository.UserRepository;
import com.ridehailing.ridehailinglogistics.repository.WalletRepository;
import com.ridehailing.ridehailinglogistics.repository.WalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletService {

    private static final Set<String> ALLOWED_PROVIDERS = Set.of(
            "VNPAY", "ZALOPAY", "MBBANK", "TECHCOMBANK", "VIETCOMBANK", "ACB", "BIDV", "VIETINBANK"
    );
    private static final int TOPUP_OTP_MINUTES = 5;

    private final WalletRepository walletRepo;
    private final WalletTransactionRepository txRepo;
    private final UserRepository userRepo;
    private final StringRedisTemplate redis;
    private final MailService mailService;

    public Wallet getOrCreateWallet(Long ownerId, String ownerType) {
        return walletRepo.findByOwnerIdAndOwnerType(ownerId, ownerType)
                .orElseGet(() -> walletRepo.save(Wallet.builder()
                        .ownerId(ownerId)
                        .ownerType(ownerType)
                        .balance(0.0)
                        .build()));
    }

    public List<WalletTransaction> getHistory(Long walletId) {
        return txRepo.findAll().stream()
                .filter(t -> t.getWalletId().equals(walletId))
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .toList();
    }

    @Transactional
    public TopupInitiateResponse initiateTopup(TopupInitiateRequest req) {
        String provider = req.getProvider().trim().toUpperCase();
        if (!ALLOWED_PROVIDERS.contains(provider)) {
            throw new BadRequestException("Phương thức nạp tiền không hỗ trợ: " + provider);
        }
        User user = userRepo.findById(req.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new BadRequestException("Tài khoản chưa có Gmail để nhận OTP nạp tiền");
        }

        // Đảm bảo ví tồn tại
        getOrCreateWallet(req.getCustomerId(), "CUSTOMER");

        String topupId = "TOPUP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String otp = String.format("%06d", new SecureRandom().nextInt(999999));

        // Lưu metadata + OTP vào Redis (TTL 5 phút)
        redis.opsForValue().set("wallet:topup:meta:" + topupId,
                req.getCustomerId() + "|" + req.getAmount() + "|" + provider,
                Duration.ofMinutes(TOPUP_OTP_MINUTES));
        redis.opsForValue().set("wallet:topup:otp:" + topupId, otp,
                Duration.ofMinutes(TOPUP_OTP_MINUTES));

        mailService.sendTopupOtp(user.getEmail(), topupId, provider, req.getAmount(), otp);

        return TopupInitiateResponse.builder()
                .topupId(topupId)
                .customerId(req.getCustomerId())
                .amount(req.getAmount())
                .provider(provider)
                .message("Đã gửi mã OTP nạp tiền qua " + provider + " về Gmail " + user.getEmail())
                .build();
    }

    @Transactional
    public TopupConfirmResponse confirmTopup(TopupConfirmRequest req) {
        String topupId = req.getTopupId().trim();
        String storedOtp = redis.opsForValue().get("wallet:topup:otp:" + topupId);
        String meta = redis.opsForValue().get("wallet:topup:meta:" + topupId);

        if (storedOtp == null || meta == null) {
            throw new BadRequestException("Mã giao dịch nạp tiền không tồn tại hoặc đã hết hạn");
        }
        if (!storedOtp.equals(req.getOtp().trim())) {
            throw new BadRequestException("Mã OTP nạp tiền không đúng");
        }

        String[] parts = meta.split("\\|");
        Long customerId = Long.parseLong(parts[0]);
        Double amount = Double.parseDouble(parts[1]);
        String provider = parts[2];

        Wallet wallet = getOrCreateWallet(customerId, "CUSTOMER");
        wallet.setBalance(wallet.getBalance() + amount);
        walletRepo.save(wallet);

        WalletTransaction tx = WalletTransaction.builder()
                .walletId(wallet.getId())
                .tripId(null)
                .amount(amount)
                .type("TOPUP")
                .description("Nạp " + String.format("%,.0f", amount) + " VND qua " + provider + " (Mã GD: " + topupId + ")")
                .build();
        txRepo.save(tx);

        redis.delete("wallet:topup:otp:" + topupId);
        redis.delete("wallet:topup:meta:" + topupId);

        return TopupConfirmResponse.builder()
                .topupId(topupId)
                .walletId(wallet.getId())
                .customerId(customerId)
                .amountAdded(amount)
                .newBalance(wallet.getBalance())
                .provider(provider)
                .status("COMPLETED")
                .build();
    }
}