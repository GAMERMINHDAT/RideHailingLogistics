package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PricingService {

    private final LocationService locationService;
    private final TripRepository tripRepo;
    private final StringRedisTemplate redis;

    @Value("${app.pricing.base-fare}")
    private double baseFare;

    @Value("${app.pricing.per-km}")
    private double perKm;

    @Value("${app.pricing.min-fare}")
    private double minFare;

    @Value("${app.pricing.surge-max}")
    private double surgeMax;

    @Value("${app.pricing.haversine-multiplier}")
    private double haversineMultiplier;

    public double calculateDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        double earthRadius = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadius * c * haversineMultiplier;
    }

    /**
     * Tính hệ số Surge Pricing động dựa trên mật độ tài xế xung quanh vs số chuyến đang tìm xe,
     * đồng thời cache rule giá vào Redis.
     */
    public double calculateSurge(double pickupLat, double pickupLng) {
        String cacheKey = String.format("pricing:surge:%.2f:%.2f", pickupLat, pickupLng);
        String cached = redis.opsForValue().get(cacheKey);
        if (cached != null) {
            try {
                return Double.parseDouble(cached);
            } catch (NumberFormatException ignored) {
            }
        }

        List<Long> nearbyDrivers = locationService.findNearbyDrivers(pickupLat, pickupLng, 3.0);
        long demandCount = tripRepo.countByStatus("MATCHING") + tripRepo.countByStatus("PENDING_PAYMENT");

        double surge = 1.0;
        if (nearbyDrivers.isEmpty()) {
            surge = Math.min(surgeMax, 1.3);
        } else if (demandCount > nearbyDrivers.size()) {
            double ratio = (double) demandCount / nearbyDrivers.size();
            surge = Math.min(surgeMax, Math.round((1.0 + (ratio - 1.0) * 0.25) * 10.0) / 10.0);
        }

        redis.opsForValue().set(cacheKey, String.valueOf(surge), Duration.ofSeconds(30));
        return surge;
    }

    public double calculateFare(double distanceKm, double surgeMultiplier) {
        double raw = baseFare + (distanceKm * perKm);
        double fare = raw * surgeMultiplier;
        return Math.max(minFare, Math.round(fare / 1000.0) * 1000.0);
    }
}
