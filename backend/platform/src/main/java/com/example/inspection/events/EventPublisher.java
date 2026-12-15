package com.example.inspection.events;

import com.example.inspection.config.RabbitConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;

/**
 * Publishes domain events to RabbitMQ (rip.events). Failures are logged and
 * swallowed so event delivery never breaks the core task/alarm transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publish(String type, Map<String, Object> data) {
        doPublish(type, data);
    }

    public void publishAfterCommit(String type, Map<String, Object> data) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doPublish(type, data);
                }
            });
        } else {
            doPublish(type, data);
        }
    }

    private void doPublish(String type, Map<String, Object> data) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, type, new EventEnvelope(type, data));
        } catch (Exception e) {
            log.warn("Event publish failed type={}: {}", type, e.getMessage());
        }
    }
}
