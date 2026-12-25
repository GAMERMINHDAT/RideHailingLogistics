package com.ridehailing.ridehailinglogistics.dto.wallet;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TopupInitiateResponse {
    private String topupId;
    private Long customerId;
    private Double amount;
    private String provider;
    private String message;
}