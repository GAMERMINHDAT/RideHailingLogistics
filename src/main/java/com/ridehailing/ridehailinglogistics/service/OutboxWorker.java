package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.entity.OutboxEvent;
import com.ridehailing.ridehailinglogistics.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class OutboxWorker {

    private final OutboxEventRepository outboxRepo;
    private final StringRedisTemplate redis;

    @Scheduled(fixedDelayString = "${app.events.outbox.poll-interval-ms:5000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> events = outboxRepo.findTop100BySentFalseOrderByIdAsc();
        for (OutboxEvent ev : events) {
            try {
                redis.convertAndSend(ev.getRoutingKey(), ev.getPayload());
                ev.setSent(true);
                ev.setSentAt(LocalDateTime.now());
                outboxRepo.save(ev);
            } catch (Exception ex) {
                // Giữ sent=false để lần sau retry
            }
        }
    }
}