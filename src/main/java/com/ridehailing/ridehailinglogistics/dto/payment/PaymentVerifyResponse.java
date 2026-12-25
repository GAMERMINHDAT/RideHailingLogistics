package com.ridehailing.ridehailinglogistics.dto.payment;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PaymentVerifyResponse {
    private Long paymentId;
    private String tripId;
    private String status;
    private String tripStatus;
    private String gatewayTxnId;
}