package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.entity.*;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefundService {

    private final PaymentRepository paymentRepo;
    private final RefundRepository refundRepo;
    private final TripRepository tripRepo;
    private final WalletRepository walletRepo;
    private final WalletTransactionRepository walletTxRepo;
    private final OutboxService outboxService;

    @Transactional
    public Refund refundTrip(String tripId, String reason) {
        Payment payment = paymentRepo.findTopByTripIdAndStatusOrderByIdDesc(tripId, "PAID")
                .orElseThrow(() -> new NotFoundException("Không có giao dịch đã thanh toán cho chuyến này"));

        if ("CASH".equalsIgnoreCase(payment.getMethod())) {
            throw new BadRequestException("Chuyến thanh toán tiền mặt không cần hoàn tiền online");
        }
        return executeRefund(payment, tripId, reason);
    }

    /**
     * Tự động hoàn tiền vào ví khách hàng nếu chuyến đã thanh toán qua ONLINE hoặc WALLET.
     */
    @Transactional
    public Optional<Refund> refundIfPaid(String tripId, String reason) {
        Optional<Payment> paidOpt = paymentRepo.findTopByTripIdAndStatusOrderByIdDesc(tripId, "PAID");
        if (paidOpt.isEmpty()) {
            return Optional.empty();
        }
        Payment payment = paidOpt.get();
        if ("CASH".equalsIgnoreCase(payment.getMethod())) {
            return Optional.empty();
        }
        return Optional.of(executeRefund(payment, tripId, reason));
    }

    private Refund executeRefund(Payment payment, String tripId, String reason) {
        Refund refund = Refund.builder()
                .paymentId(payment.getId())
                .tripId(tripId)
                .amount(payment.getAmount())
                .reason(reason)
                .status("COMPLETED")
                .gatewayRefundId("RFD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .completedAt(LocalDateTime.now())
                .build();
        refundRepo.save(refund);

        payment.setStatus("REFUNDED");
        paymentRepo.save(payment);

        Trip trip = tripRepo.findById(tripId).orElse(null);
        if (trip != null) {
            trip.setPaymentStatus("REFUNDED");
            tripRepo.save(trip);

            Wallet wallet = walletRepo.findByOwnerIdAndOwnerType(trip.getCustomerId(), "CUSTOMER")
                    .orElseGet(() -> walletRepo.save(Wallet.builder()
                            .ownerId(trip.getCustomerId()).ownerType("CUSTOMER").balance(0.0).build()));
            wallet.setBalance(wallet.getBalance() + payment.getAmount());
            walletRepo.save(wallet);

            walletTxRepo.save(WalletTransaction.builder()
                    .walletId(wallet.getId())
                    .tripId(tripId)
                    .amount(payment.getAmount())
                    .type("REFUND")
                    .description("Hoàn tiền chuyến " + tripId + " (" + reason + ")")
                    .build());
        }

        outboxService.saveEvent("REFUND", refund.getId().toString(),
                "RefundCompletedEvent", "events:payment.refunded",
                Map.of("tripId", tripId, "refundId", refund.getId(), "amount", refund.getAmount(), "reason", reason));

        return refund;
    }
}
