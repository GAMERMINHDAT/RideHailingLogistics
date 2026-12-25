package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.entity.Trip;
import com.ridehailing.ridehailinglogistics.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentTimeoutScheduler {

    private final TripRepository tripRepo;
    private final StringRedisTemplate redis;
    private final OutboxService outboxService;

    @Scheduled(fixedDelay = 10000)
    @Transactional
    public void scanExpiredPayments() {
        List<Trip> expired = tripRepo.findByStatusAndPaymentExpiresAtBefore(
                "PENDING_PAYMENT", LocalDateTime.now());

        for (Trip trip : expired) {
            trip.setStatus("CANCELLED");
            trip.setPaymentStatus("FAILED");
            trip.setCancelReason("PAYMENT_TIMEOUT");
            tripRepo.save(trip);

            redis.delete("trip:pay:timeout:" + trip.getId());
            outboxService.saveEvent("TRIP", trip.getId(), "TripCancelledEvent",
                    "events:trips.cancelled",
                    Map.of("tripId", trip.getId(), "reason", "PAYMENT_TIMEOUT"));
        }
    }
}