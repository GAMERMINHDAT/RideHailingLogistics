package com.ridehailing.ridehailinglogistics.dto.payment;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class OnlinePaymentInitRequest {
    @NotBlank
    private String tripId;

    @NotBlank
    private String provider;
}