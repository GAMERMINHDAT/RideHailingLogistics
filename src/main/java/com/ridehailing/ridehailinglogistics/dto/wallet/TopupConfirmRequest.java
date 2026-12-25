package com.ridehailing.ridehailinglogistics.dto.wallet;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class TopupConfirmRequest {
    @NotBlank(message = "Thiếu mã giao dịch topupId")
    private String topupId;

    @NotBlank(message = "Thiếu mã OTP")
    private String otp;
}