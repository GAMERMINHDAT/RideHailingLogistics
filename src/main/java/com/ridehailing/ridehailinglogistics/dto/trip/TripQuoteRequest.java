package com.ridehailing.ridehailinglogistics.dto.trip;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter
public class TripQuoteRequest {
    @NotNull
    private Long customerId;

    @NotBlank
    private String tripType;

    private String pickupAddress;
    @NotNull
    private Double pickupLat;
    @NotNull
    private Double pickupLng;

    private String dropoffAddress;
    @NotNull
    private Double dropoffLat;
    @NotNull
    private Double dropoffLng;
}