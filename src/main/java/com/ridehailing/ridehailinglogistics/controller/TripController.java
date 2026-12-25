package com.ridehailing.ridehailinglogistics.controller;

import com.ridehailing.ridehailinglogistics.dto.ApiResponse;
import com.ridehailing.ridehailinglogistics.dto.trip.TripQuoteRequest;
import com.ridehailing.ridehailinglogistics.dto.trip.TripQuoteResponse;
import com.ridehailing.ridehailinglogistics.entity.Trip;
import com.ridehailing.ridehailinglogistics.repository.TripRepository;
import com.ridehailing.ridehailinglogistics.service.DispatchService;
import com.ridehailing.ridehailinglogistics.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;
    private final DispatchService dispatchService;
    private final TripRepository tripRepo;

    @PostMapping("/quote")
    public ResponseEntity<ApiResponse<TripQuoteResponse>> quote(@Valid @RequestBody TripQuoteRequest req) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã tính giá đề xuất. Vui lòng thanh toán trong 5 phút để giữ chuyến.",
                tripService.createQuote(req)));
    }

    @GetMapping("/{tripId}")
    public ResponseEntity<ApiResponse<Trip>> getTrip(@PathVariable String tripId) {
        return ResponseEntity.ok(ApiResponse.ok("OK", tripService.getTripOrThrow(tripId)));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<Trip>>> getCustomerTrips(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.ok("OK", tripRepo.findByCustomerIdOrderByCreatedAtDesc(customerId)));
    }

    @GetMapping("/driver/{driverId}")
    public ResponseEntity<ApiResponse<List<Trip>>> getDriverTrips(@PathVariable Long driverId) {
        return ResponseEntity.ok(ApiResponse.ok("OK", tripRepo.findByDriverIdOrderByCreatedAtDesc(driverId)));
    }

    @PostMapping("/{tripId}/dispatch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dispatch(@PathVariable String tripId) {
        return ResponseEntity.ok(ApiResponse.ok("Đã quét tìm tài xế", dispatchService.dispatchTrip(tripId)));
    }

    @PostMapping("/{tripId}/accept")
    public ResponseEntity<ApiResponse<Trip>> acceptTrip(
            @PathVariable String tripId,
            @RequestParam Long driverId) {
        return ResponseEntity.ok(ApiResponse.ok("Tài xế đã nhận chuyến", dispatchService.acceptTrip(tripId, driverId)));
    }

    @PostMapping("/{tripId}/state")
    public ResponseEntity<ApiResponse<Trip>> updateState(
            @PathVariable String tripId,
            @RequestParam String state) {
        return ResponseEntity.ok(ApiResponse.ok("Đã cập nhật trạng thái chuyến",
                dispatchService.updateTripState(tripId, state)));
    }

    @PostMapping("/{tripId}/fail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> failTrip(
            @PathVariable String tripId,
            @RequestParam(defaultValue = "DELIVERY_FAILED") String reason) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã ghi nhận sự cố chuyến và xử lý hoàn tiền (nếu đã thanh toán)",
                dispatchService.failTrip(tripId, reason)));
    }

    @PostMapping("/{tripId}/cancel")
    public ResponseEntity<ApiResponse<?>> cancelTrip(
            @PathVariable String tripId,
            @RequestParam(defaultValue = "USER_CANCELLED") String reason) {
        tripService.cancelTrip(tripId, reason);
        return ResponseEntity.ok(ApiResponse.ok("Đã hủy chuyến", Map.of("tripId", tripId)));
    }
}
