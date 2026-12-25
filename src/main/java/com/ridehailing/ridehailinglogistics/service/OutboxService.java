package com.ridehailing.ridehailinglogistics.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridehailing.ridehailinglogistics.entity.OutboxEvent;
import com.ridehailing.ridehailinglogistics.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public void saveEvent(String aggregateType, String aggregateId, String eventType,
                          String routingKey, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            OutboxEvent ev = OutboxEvent.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .routingKey(routingKey)
                    .payload(json)
                    .sent(false)
                    .build();
            outboxRepo.save(ev);
        } catch (Exception e) {
            throw new RuntimeException("Không thể lưu outbox event", e);
        }
    }

    public void saveEventMap(String aggregateType, String aggregateId, String eventType,
                             String routingKey, Map<String, Object> payload) {
        saveEvent(aggregateType, aggregateId, eventType, routingKey, payload);
    }
}