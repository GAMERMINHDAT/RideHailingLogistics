package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.dto.trip.TripQuoteRequest;
import com.ridehailing.ridehailinglogistics.dto.trip.TripQuoteResponse;
import com.ridehailing.ridehailinglogistics.entity.Trip;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.repository.DriverRepository;
import com.ridehailing.ridehailinglogistics.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TripService {

    private final TripRepository tripRepo;
    private final DriverRepository driverRepo;
    private final PricingService pricingService;
    private final StringRedisTemplate redis;
    private final OutboxService outboxService;
    private final RefundService refundService;

    private static final int PAYMENT_TIMEOUT_MINUTES = 5;

    @Transactional
    public TripQuoteResponse createQuote(TripQuoteRequest req) {
        if (!"RIDE".equalsIgnoreCase(req.getTripType()) && !"DELIVERY".equalsIgnoreCase(req.getTripType())) {
            throw new BadRequestException("tripType chỉ hỗ trợ RIDE hoặc DELIVERY");
        }

        double distanceKm = pricingService.calculateDistanceKm(
                req.getPickupLat(), req.getPickupLng(),
                req.getDropoffLat(), req.getDropoffLng());
        double surge = pricingService.calculateSurge(req.getPickupLat(), req.getPickupLng());
        double fare = pricingService.calculateFare(distanceKm, surge);

        String tripId = "TRIP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(PAYMENT_TIMEOUT_MINUTES);

        Trip trip = Trip.builder()
                .id(tripId)
                .customerId(req.getCustomerId())
                .tripType(req.getTripType().toUpperCase())
                .pickupAddress(req.getPickupAddress())
                .pickupLat(req.getPickupLat())
                .pickupLng(req.getPickupLng())
                .dropoffAddress(req.getDropoffAddress())
                .dropoffLat(req.getDropoffLat())
                .dropoffLng(req.getDropoffLng())
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .distanceKm(distanceKm)
                .surgeMultiplier(surge)
                .estimatedFare(fare)
                .paymentExpiresAt(expiresAt)
                .build();
        tripRepo.save(trip);

        redis.opsForValue().set("trip:pay:timeout:" + tripId, "1",
                Duration.ofMinutes(PAYMENT_TIMEOUT_MINUTES));

        return TripQuoteResponse.builder()
                .tripId(tripId)
                .tripType(trip.getTripType())
                .status(trip.getStatus())
                .paymentStatus(trip.getPaymentStatus())
                .distanceKm(distanceKm)
                .surgeMultiplier(surge)
                .estimatedFare(fare)
                .paymentExpiresAt(expiresAt)
                .paymentTimeoutSeconds(PAYMENT_TIMEOUT_MINUTES * 60)
                .build();
    }

    public Trip getTripOrThrow(String tripId) {
        return tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến " + tripId));
    }

    @Transactional
    public void cancelTrip(String tripId, String reason) {
        Trip trip = getTripOrThrow(tripId);
        if ("COMPLETED".equals(trip.getStatus())) {
            throw new BadRequestException("Không thể hủy chuyến đã hoàn thành");
        }
        if (trip.getDriverId() != null) {
            driverRepo.findById(trip.getDriverId()).ifPresent(d -> {
                d.setStatus("ONLINE");
                driverRepo.save(d);
            });
        }
        trip.setStatus("CANCELLED");
        trip.setCancelReason(reason);
        if ("PENDING_PAYMENT".equals(trip.getPaymentStatus()) || "UNPAID".equals(trip.getPaymentStatus())) {
            trip.setPaymentStatus("FAILED");
        }
        tripRepo.save(trip);
        redis.delete("trip:pay:timeout:" + tripId);
        redis.delete("trip:offer:" + tripId);

        boolean refunded = refundService.refundIfPaid(tripId, reason).isPresent();

        outboxService.saveEvent("TRIP", tripId, "TripCancelledEvent",
                "events:trips.cancelled",
                Map.of("tripId", tripId, "reason", reason, "refunded", refunded));
    }
}