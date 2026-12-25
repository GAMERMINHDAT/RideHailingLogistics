package com.ridehailing.ridehailinglogistics.dto.payment;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OnlinePaymentInitResponse {
    private Long paymentId;
    private String provider;
    private Double amount;
    private String message;
}