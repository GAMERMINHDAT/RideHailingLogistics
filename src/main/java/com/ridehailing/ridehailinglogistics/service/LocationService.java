package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LocationService {

    private static final String GEO_KEY = "drivers:geo";

    private final StringRedisTemplate redis;
    private final DriverRepository driverRepo;

    public void updateDriverLocation(Long driverId, double lat, double lng, String status) {
        // Redis GEO lưu theo thứ tự (lng, lat)
        redis.opsForGeo().add(GEO_KEY, new Point(lng, lat), String.valueOf(driverId));
        redis.opsForValue().set("loc:driver:" + driverId, lat + "," + lng);

        driverRepo.findById(driverId).ifPresent(driver -> {
            driver.setCurrentLat(lat);
            driver.setCurrentLng(lng);
            if (status != null && !status.isBlank()) {
                driver.setStatus(status.toUpperCase());
            }
            driverRepo.save(driver);
        });
    }

    @SuppressWarnings("unchecked")
    public List<Long> findNearbyDrivers(double lat, double lng, double radiusKm) {
        GeoReference<String> reference =
                (GeoReference<String>) (GeoReference<?>) GeoReference.fromCoordinate(lng, lat);

        GeoResults<RedisGeoCommands.GeoLocation<String>> results = redis.opsForGeo().search(
                GEO_KEY,
                reference,
                new Distance(radiusKm, Metrics.KILOMETERS),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                        .includeDistance()
                        .sortAscending()
                        .limit(20)
        );
        if (results == null) return List.of();
        return results.getContent().stream()
                .map(r -> Long.parseLong(r.getContent().getName()))
                .toList();
    }
}