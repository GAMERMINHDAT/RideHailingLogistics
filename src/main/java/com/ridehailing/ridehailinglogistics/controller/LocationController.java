package com.ridehailing.ridehailinglogistics.controller;

import com.ridehailing.ridehailinglogistics.dto.ApiResponse;
import com.ridehailing.ridehailinglogistics.service.LocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/location")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @PostMapping("/driver/{driverId}")
    public ResponseEntity<ApiResponse<?>> update(
            @PathVariable Long driverId,
            @RequestBody Map<String, Object> body) {
        double lat = Double.parseDouble(body.get("lat").toString());
        double lng = Double.parseDouble(body.get("lng").toString());
        String status = body.get("status") != null ? body.get("status").toString() : "ONLINE";
        locationService.updateDriverLocation(driverId, lat, lng, status);
        return ResponseEntity.ok(ApiResponse.ok("Đã cập nhật vị trí tài xế", null));
    }

    @GetMapping("/nearby")
    public ResponseEntity<ApiResponse<List<Long>>> nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam(defaultValue = "2") double radiusKm) {
        return ResponseEntity.ok(ApiResponse.ok("OK",
                locationService.findNearbyDrivers(lat, lng, radiusKm)));
    }
}