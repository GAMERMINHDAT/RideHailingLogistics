package com.ridehailing.ridehailinglogistics.controller;

import com.ridehailing.ridehailinglogistics.dto.ApiResponse;
import com.ridehailing.ridehailinglogistics.dto.wallet.*;
import com.ridehailing.ridehailinglogistics.entity.Wallet;
import com.ridehailing.ridehailinglogistics.entity.WalletTransaction;
import com.ridehailing.ridehailinglogistics.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    // Xem số dư ví và lịch sử giao dịch
    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getWallet(@PathVariable Long customerId) {
        Wallet wallet = walletService.getOrCreateWallet(customerId, "CUSTOMER");
        List<WalletTransaction> history = walletService.getHistory(wallet.getId());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("walletId", wallet.getId());
        data.put("customerId", customerId);
        data.put("balance", wallet.getBalance());
        data.put("transactions", history);
        return ResponseEntity.ok(ApiResponse.ok("Lấy thông tin ví thành công", data));
    }

    // Bước 1: Khởi tạo nạp tiền (VNPAY / ZALOPAY / MBBANK...) -> gửi OTP về Gmail
    @PostMapping("/topup/initiate")
    public ResponseEntity<ApiResponse<TopupInitiateResponse>> initiateTopup(
            @Valid @RequestBody TopupInitiateRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Khởi tạo nạp tiền thành công. Vui lòng nhập OTP từ Gmail.",
                walletService.initiateTopup(req)));
    }

    // Bước 2: Nhập OTP để cộng tiền vào ví
    @PostMapping("/topup/confirm")
    public ResponseEntity<ApiResponse<TopupConfirmResponse>> confirmTopup(
            @Valid @RequestBody TopupConfirmRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Nạp tiền vào ví thành công",
                walletService.confirmTopup(req)));
    }
}