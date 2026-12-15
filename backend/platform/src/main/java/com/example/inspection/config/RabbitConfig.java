package com.example.inspection.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String TELEMETRY_EXCHANGE = "rip.telemetry";
    public static final String TELEMETRY_QUEUE = "telemetry.ingest";
    public static final String EVENTS_EXCHANGE = "rip.events";
    public static final String WS_QUEUE = "ws.push";
    public static final String DLX_EXCHANGE = "rip.dlx";
    public static final String TELEMETRY_DLQ = "telemetry.dlq";
    public static final String WS_DLQ = "ws.dlq";

    @Bean
    public DirectExchange telemetryExchange() {
        return new DirectExchange(TELEMETRY_EXCHANGE, true, false);
    }

    @Bean
    public Queue telemetryQueue() {
        return QueueBuilder.durable(TELEMETRY_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(TELEMETRY_DLQ)
                .build();
    }

    @Bean
    public Binding telemetryBinding(@Qualifier("telemetryQueue") Queue queue,
                                    @Qualifier("telemetryExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with("telemetry");
    }

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue wsQueue() {
        return QueueBuilder.durable(WS_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(WS_DLQ)
                .build();
    }

    @Bean
    public Binding wsBinding(@Qualifier("wsQueue") Queue queue,
                             @Qualifier("eventsExchange") TopicExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with("#");
    }

    @Bean
    public DirectExchange dlxExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue telemetryDlq() {
        return QueueBuilder.durable(TELEMETRY_DLQ).build();
    }

    @Bean
    public Queue wsDlq() {
        return QueueBuilder.durable(WS_DLQ).build();
    }

    @Bean
    public Binding telemetryDlqBinding(@Qualifier("telemetryDlq") Queue queue,
                                       @Qualifier("dlxExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(TELEMETRY_DLQ);
    }

    @Bean
    public Binding wsDlqBinding(@Qualifier("wsDlq") Queue queue,
                                @Qualifier("dlxExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(WS_DLQ);
    }

    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
