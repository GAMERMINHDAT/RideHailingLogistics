package com.ridehailing.ridehailinglogistics.dto.wallet;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TopupConfirmResponse {
    private String topupId;
    private Long walletId;
    private Long customerId;
    private Double amountAdded;
    private Double newBalance;
    private String provider;
    private String status;
}