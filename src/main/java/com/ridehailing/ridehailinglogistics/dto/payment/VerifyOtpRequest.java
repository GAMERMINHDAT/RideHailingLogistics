package com.ridehailing.ridehailinglogistics.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter
public class VerifyOtpRequest {
    @NotNull
    private Long paymentId;

    @NotBlank
    private String otp;
}