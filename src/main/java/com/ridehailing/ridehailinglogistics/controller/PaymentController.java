package com.ridehailing.ridehailinglogistics.controller;

import com.ridehailing.ridehailinglogistics.dto.ApiResponse;
import com.ridehailing.ridehailinglogistics.dto.payment.*;
import com.ridehailing.ridehailinglogistics.entity.Refund;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/cash")
    public ResponseEntity<ApiResponse<PaymentVerifyResponse>> confirmCash(
            @Valid @RequestBody CashPaymentRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã xác nhận thanh toán tiền mặt. Đang tìm tài xế...",
                paymentService.confirmCash(req)));
    }

    @PostMapping("/online/initiate")
    public ResponseEntity<ApiResponse<OnlinePaymentInitResponse>> initiateOnline(
            @Valid @RequestBody OnlinePaymentInitRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã gửi mã OTP thanh toán về Gmail",
                paymentService.initiateOnline(req)));
    }

    @PostMapping("/online/verify")
    public ResponseEntity<ApiResponse<PaymentVerifyResponse>> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Thanh toán thành công. Đang tìm tài xế...",
                paymentService.verifyOtp(req)));
    }

    @PostMapping("/online/resend-otp")
    public ResponseEntity<ApiResponse<OnlinePaymentInitResponse>> resendOtp(
            @RequestBody Map<String, Long> body) {
        Long paymentId = body.get("paymentId");
        if (paymentId == null) {
            throw new BadRequestException("Thiếu paymentId");
        }
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã gửi lại mã OTP thanh toán mới về Gmail (hiệu lực 2 phút)",
                paymentService.resendPaymentOtp(paymentId)));
    }

    @PostMapping("/refund")
    public ResponseEntity<ApiResponse<Refund>> refund(@Valid @RequestBody RefundRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã xử lý hoàn tiền",
                paymentService.refundTrip(req.getTripId(), req.getReason())));
    }

    // Thanh toán chuyến bằng Ví điện tử ảo
    @PostMapping("/wallet")
    public ResponseEntity<ApiResponse<PaymentVerifyResponse>> payWithWallet(
            @RequestBody Map<String, String> body) {
        String tripId = body.get("tripId");
        if (tripId == null || tripId.isBlank()) {
            throw new BadRequestException("Thiếu tripId");
        }
        return ResponseEntity.ok(ApiResponse.ok(
                "Thanh toán bằng ví ảo thành công. Đang tìm tài xế...",
                paymentService.payTripWithWallet(tripId)));
    }
}