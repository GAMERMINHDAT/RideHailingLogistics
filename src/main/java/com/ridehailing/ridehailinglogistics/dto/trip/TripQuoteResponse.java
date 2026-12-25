package com.ridehailing.ridehailinglogistics.dto.trip;

import lombok.*;
import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TripQuoteResponse {
    private String tripId;
    private String tripType;
    private String status;
    private String paymentStatus;
    private Double distanceKm;
    private Double surgeMultiplier;
    private Double estimatedFare;
    private LocalDateTime paymentExpiresAt;
    private int paymentTimeoutSeconds;
}