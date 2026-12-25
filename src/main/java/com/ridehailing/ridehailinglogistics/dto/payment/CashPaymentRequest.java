package com.ridehailing.ridehailinglogistics.dto.payment;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class CashPaymentRequest {
    @NotBlank
    private String tripId;
}