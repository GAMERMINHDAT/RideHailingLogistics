package com.ridehailing.ridehailinglogistics.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridehailing.ridehailinglogistics.entity.Driver;
import com.ridehailing.ridehailinglogistics.entity.Trip;
import com.ridehailing.ridehailinglogistics.entity.Wallet;
import com.ridehailing.ridehailinglogistics.entity.WalletTransaction;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.repository.DriverRepository;
import com.ridehailing.ridehailinglogistics.repository.TripRepository;
import com.ridehailing.ridehailinglogistics.repository.WalletRepository;
import com.ridehailing.ridehailinglogistics.repository.WalletTransactionRepository;
import com.ridehailing.ridehailinglogistics.websocket.SessionRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {

    private final TripRepository tripRepo;
    private final DriverRepository driverRepo;
    private final WalletRepository walletRepo;
    private final WalletTransactionRepository walletTxRepo;
    private final LocationService locationService;
    private final SessionRegistry sessionRegistry;
    private final OutboxService outboxService;
    private final RefundService refundService;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.payment.commission-rate:0.20}")
    private double commissionRate;

    public void dispatchAfterCommit(String tripId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    CompletableFuture.runAsync(() ->
                            transactionTemplate.executeWithoutResult(status -> dispatchTrip(tripId)));
                }
            });
        } else {
            transactionTemplate.executeWithoutResult(status -> dispatchTrip(tripId));
        }
    }

    /**
     * Tìm tài xế ONLINE gần nhất qua Redis GEO và đẩy RIDE_OFFER qua WebSocket.
     */
    @Transactional
    public Map<String, Object> dispatchTrip(String tripId) {
        Trip trip = tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến " + tripId));
        if (!"MATCHING".equals(trip.getStatus())) {
            return Map.of("tripId", tripId, "status", trip.getStatus());
        }

        List<Long> candidateIds = locationService.findNearbyDrivers(trip.getPickupLat(), trip.getPickupLng(), 5.0);
        if (candidateIds.isEmpty()) {
            candidateIds = locationService.findNearbyDrivers(trip.getPickupLat(), trip.getPickupLng(), 15.0);
        }

        Driver chosen = null;
        if (!candidateIds.isEmpty()) {
            Map<Long, Driver> driverMap = new LinkedHashMap<>();
            for (Driver d : driverRepo.findAllById(candidateIds)) {
                driverMap.put(d.getId(), d);
            }
            // Ưu tiên tài xế gần nhất đang ONLINE và có WebSocket session mở
            for (Long id : candidateIds) {
                Driver d = driverMap.get(id);
                if (d != null && "ONLINE".equalsIgnoreCase(d.getStatus())
                        && sessionRegistry.getDriverSession(id) != null
                        && sessionRegistry.getDriverSession(id).isOpen()) {
                    chosen = d;
                    break;
                }
            }
            // Fallback: tài xế gần nhất đang ONLINE trong DB
            if (chosen == null) {
                for (Long id : candidateIds) {
                    Driver d = driverMap.get(id);
                    if (d != null && "ONLINE".equalsIgnoreCase(d.getStatus())) {
                        chosen = d;
                        break;
                    }
                }
            }
        }

        if (chosen == null) {
            trip.setStatus("NO_DRIVER_FOUND");
            trip.setCancelReason("NO_DRIVER");
            tripRepo.save(trip);
            boolean refunded = refundService.refundIfPaid(tripId, "NO_DRIVER").isPresent();
            outboxService.saveEvent("TRIP", tripId, "TripNoDriverEvent",
                    "events:trips.no_driver",
                    Map.of("tripId", tripId, "reason", "NO_DRIVER", "refunded", refunded));
            return Map.of("tripId", tripId, "status", "NO_DRIVER_FOUND", "refunded", refunded);
        }

        // Lưu offer vào Redis (TTL 30s) và push RIDE_OFFER qua WebSocket cho tài xế
        redis.opsForValue().set("trip:offer:" + tripId, String.valueOf(chosen.getId()), Duration.ofSeconds(30));

        Map<String, Object> offer = new LinkedHashMap<>();
        offer.put("type", "RIDE_OFFER");
        offer.put("tripId", trip.getId());
        offer.put("driverId", chosen.getId());
        offer.put("tripType", trip.getTripType());
        offer.put("pickupLat", trip.getPickupLat());
        offer.put("pickupLng", trip.getPickupLng());
        offer.put("pickupAddress", trip.getPickupAddress());
        offer.put("dropoffLat", trip.getDropoffLat());
        offer.put("dropoffLng", trip.getDropoffLng());
        offer.put("dropoffAddress", trip.getDropoffAddress());
        offer.put("estimatedFare", trip.getEstimatedFare());

        boolean pushed = false;
        try {
            pushed = sessionRegistry.sendToDriver(chosen.getId(), objectMapper.writeValueAsString(offer));
        } catch (Exception e) {
            log.warn("Không gửi được RIDE_OFFER qua WS cho driver {}: {}", chosen.getId(), e.getMessage());
        }

        outboxService.saveEvent("TRIP", tripId, "TripOfferedEvent",
                "events:trips.offered",
                Map.of("tripId", tripId, "driverId", chosen.getId(), "wsPushed", pushed));

        return Map.of("tripId", tripId, "status", "MATCHING", "offeredDriverId", chosen.getId(), "wsPushed", pushed);
    }

    /**
     * Tài xế chấp nhận chuyến (qua REST hoặc WebSocket ACCEPT_TRIP).
     */
    @Transactional
    public Trip acceptTrip(String tripId, Long driverId) {
        Trip trip = tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến " + tripId));
        if (!"MATCHING".equals(trip.getStatus())) {
            throw new BadRequestException("Chuyến không ở trạng thái chờ nhận (" + trip.getStatus() + ")");
        }

        Driver driver = driverRepo.findById(driverId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài xế #" + driverId));

        trip.setDriverId(driverId);
        trip.setStatus("ACCEPTED");
        tripRepo.save(trip);

        driver.setStatus("BUSY");
        driverRepo.save(driver);

        redis.delete("trip:offer:" + tripId);
        notifyTrackers(trip);

        outboxService.saveEvent("TRIP", tripId, "TripAcceptedEvent",
                "events:trips.accepted",
                Map.of("tripId", tripId, "driverId", driverId));
        return trip;
    }

    /**
     * Chuyển trạng thái chuyến đi: PICKING_UP -> IN_TRIP -> COMPLETED (tự động chia hoa hồng 20%).
     */
    @Transactional
    public Trip updateTripState(String tripId, String nextState) {
        String target = nextState.trim().toUpperCase();
        if (!Set.of("PICKING_UP", "IN_TRIP", "COMPLETED").contains(target)) {
            throw new BadRequestException("Trạng thái không hợp lệ: " + nextState);
        }

        Trip trip = tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến " + tripId));

        if ("COMPLETED".equals(trip.getStatus()) || "CANCELLED".equals(trip.getStatus())) {
            throw new BadRequestException("Chuyến đã kết thúc (" + trip.getStatus() + ")");
        }

        trip.setStatus(target);
        if ("COMPLETED".equals(target)) {
            double fare = trip.getEstimatedFare() != null ? trip.getEstimatedFare() : 0.0;
            trip.setFinalFare(fare);

            if (trip.getDriverId() != null) {
                driverRepo.findById(trip.getDriverId()).ifPresent(d -> {
                    d.setStatus("ONLINE");
                    driverRepo.save(d);
                });
                settleDriverAndPlatform(trip.getDriverId(), trip.getId(), fare);
            }

            outboxService.saveEvent("TRIP", tripId, "TripCompletedEvent",
                    "events:trips.completed",
                    Map.of("tripId", tripId, "driverId", trip.getDriverId(), "finalFare", fare));
        }

        tripRepo.save(trip);
        notifyTrackers(trip);
        return trip;
    }

    /**
     * Kịch bản xấu: Đón khách hoặc giao hàng gặp lỗi -> giải phóng tài xế, hủy chuyến và tự động hoàn tiền.
     */
    @Transactional
    public Map<String, Object> failTrip(String tripId, String reason) {
        Trip trip = tripRepo.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuyến " + tripId));
        if ("COMPLETED".equals(trip.getStatus())) {
            throw new BadRequestException("Không thể báo lỗi chuyến đã hoàn thành");
        }
        String finalReason = (reason != null && !reason.isBlank()) ? reason.trim().toUpperCase() : "DELIVERY_FAILED";

        if (trip.getDriverId() != null) {
            driverRepo.findById(trip.getDriverId()).ifPresent(d -> {
                d.setStatus("ONLINE");
                driverRepo.save(d);
            });
        }

        trip.setStatus("CANCELLED");
        trip.setCancelReason(finalReason);
        if ("PENDING_PAYMENT".equals(trip.getPaymentStatus()) || "UNPAID".equals(trip.getPaymentStatus())) {
            trip.setPaymentStatus("FAILED");
        }
        tripRepo.save(trip);
        redis.delete("trip:offer:" + tripId);
        redis.delete("trip:pay:timeout:" + tripId);

        var refundOpt = refundService.refundIfPaid(tripId, finalReason);
        notifyTrackers(trip);

        outboxService.saveEvent("TRIP", tripId, "TripFailedEvent",
                "events:trips.failed",
                Map.of("tripId", tripId, "reason", finalReason, "refunded", refundOpt.isPresent()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tripId", tripId);
        result.put("status", "CANCELLED");
        result.put("reason", finalReason);
        result.put("refunded", refundOpt.isPresent());
        refundOpt.ifPresent(r -> result.put("refundAmount", r.getAmount()));
        return result;
    }

    private void settleDriverAndPlatform(Long driverId, String tripId, double fare) {
        double commission = Math.round(fare * commissionRate);
        double driverNet = fare - commission;

        Wallet driverWallet = walletRepo.findByOwnerIdAndOwnerType(driverId, "DRIVER")
                .orElseGet(() -> walletRepo.save(Wallet.builder()
                        .ownerId(driverId).ownerType("DRIVER").balance(0.0).build()));
        driverWallet.setBalance(driverWallet.getBalance() + driverNet);
        walletRepo.save(driverWallet);

        walletTxRepo.save(WalletTransaction.builder()
                .walletId(driverWallet.getId())
                .tripId(tripId)
                .amount(driverNet)
                .type("DRIVER_EARNING")
                .description("Thu nhập 80% chuyến " + tripId)
                .build());

        Wallet platformWallet = walletRepo.findByOwnerIdAndOwnerType(0L, "PLATFORM")
                .orElseGet(() -> walletRepo.save(Wallet.builder()
                        .ownerId(0L).ownerType("PLATFORM").balance(0.0).build()));
        platformWallet.setBalance(platformWallet.getBalance() + commission);
        walletRepo.save(platformWallet);

        walletTxRepo.save(WalletTransaction.builder()
                .walletId(platformWallet.getId())
                .tripId(tripId)
                .amount(commission)
                .type("PLATFORM_COMMISSION")
                .description("Hoa hồng 20% chuyến " + tripId)
                .build());
    }

    private void notifyTrackers(Trip trip) {
        if (trip.getDriverId() == null) return;
        try {
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("type", "TRIP_EVENT");
            msg.put("tripId", trip.getId());
            msg.put("status", trip.getStatus());
            msg.put("driverId", trip.getDriverId());
            sessionRegistry.sendToTrackers(trip.getDriverId(), objectMapper.writeValueAsString(msg));
        } catch (Exception ignored) {
        }
    }
}
