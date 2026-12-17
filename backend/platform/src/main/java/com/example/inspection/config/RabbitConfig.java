package com.example.inspection.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    /** 遥测数据交换机 */
    public static final String TELEMETRY_EXCHANGE = "rip.telemetry";
    /** 遥测入库队列 */
    public static final String TELEMETRY_QUEUE = "telemetry.ingest";
    /** 业务事件交换机 */
    public static final String EVENTS_EXCHANGE = "rip.events";
    /** WebSocket 事件推送队列 */
    public static final String WS_QUEUE = "ws.push";
    /** 死信交换机 */
    public static final String DLX_EXCHANGE = "rip.dlx";
    /** 遥测死信队列 */
    public static final String TELEMETRY_DLQ = "telemetry.dlq";
    /** WebSocket 推送死信队列 */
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

    /**
     * 遥测专用批量监听容器工厂：每次批量最多 N 条消息合并为一次 TDengine 多行 INSERT，
     * 支持并发消费者并通过限制 prefetch 实现背压。ws.push 仍使用默认的单消息工厂。
     */
    @Bean
    public SimpleRabbitListenerContainerFactory telemetryBatchFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            @Value("${app.telemetry.batch-size:50}") int batchSize,
            @Value("${app.telemetry.concurrency:2}") int concurrency,
            @Value("${app.telemetry.max-concurrency:4}") int maxConcurrency,
            @Value("${app.telemetry.prefetch:100}") int prefetch) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setBatchSize(batchSize);
        factory.setConsumerBatchEnabled(true);
        factory.setConcurrentConsumers(concurrency);
        factory.setMaxConcurrentConsumers(maxConcurrency);
        factory.setPrefetchCount(prefetch);
        return factory;
    }
}
