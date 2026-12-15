package com.example.inspection.ws;

import com.example.inspection.config.RabbitConfig;
import com.example.inspection.events.EventEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WsEventListener {

    private final MonitorWebSocketHandler handler;

    @RabbitListener(queues = RabbitConfig.WS_QUEUE)
    public void onEvent(EventEnvelope event) {
        handler.broadcast(event);
    }
}
