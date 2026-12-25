package com.ridehailing.ridehailinglogistics.dto.payment;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class RefundRequest {
    @NotBlank
    private String tripId;

    @NotBlank
    private String reason;
}