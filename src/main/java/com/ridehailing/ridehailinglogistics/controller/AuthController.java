package com.ridehailing.ridehailinglogistics.controller;

import com.ridehailing.ridehailinglogistics.dto.ApiResponse;
import com.ridehailing.ridehailinglogistics.dto.auth.*;
import com.ridehailing.ridehailinglogistics.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<?>> register(@Valid @RequestBody RegisterRequest req) {
        authService.register(req);
        return ResponseEntity.ok(ApiResponse.ok(
                "Đăng ký thành công! Mã xác thực đã gửi về Gmail (có hiệu lực 2 phút).", null));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<ApiResponse<?>> resendOtp(@Valid @RequestBody ResendOtpRequest req) {
        authService.resendRegisterOtp(req);
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã gửi lại mã xác thực mới về Gmail của bạn (hiệu lực 2 phút).", null));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<?>> verifyEmail(@Valid @RequestBody VerifyEmailRequest req) {
        authService.verifyEmail(req);
        return ResponseEntity.ok(ApiResponse.ok(
                "Xác thực Gmail thành công! Bạn có thể đăng nhập bằng Gmail và mật khẩu.", null));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Đăng nhập thành công", authService.login(req)));
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleLogin(@RequestBody GoogleLoginRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Đăng nhập Google thành công",
                authService.loginWithGoogle(req)));
    }
}