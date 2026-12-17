package com.example.inspection.telemetry;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.rabbitmq.client.Channel;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryConsumerTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Robot.class);
    }

    private TelemetryMessage message() {
        return new TelemetryMessage(1L, "RBT-001", "robot", 80, 10.0, 20.0, "ONLINE", null, 1000L);
    }

    private List<Message> rawMessages(long deliveryTag) {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(deliveryTag);
        return List.of(new Message(new byte[0], properties));
    }

    private MessageConverter converterReturning(TelemetryMessage message) {
        MessageConverter converter = mock(MessageConverter.class);
        when(converter.fromMessage(any(Message.class))).thenReturn(message);
        return converter;
    }

    @Test
    void nacksBatchToDlqAfterRetriesExhausted() throws Exception {
        TdengineWriter writer = mock(TdengineWriter.class);
        RobotMapper robotMapper = mock(RobotMapper.class);
        EventPublisher publisher = mock(EventPublisher.class);
        Channel channel = mock(Channel.class);
        TelemetryConsumer consumer = new TelemetryConsumer(writer, robotMapper, publisher,
                converterReturning(message()));
        doThrow(new IllegalStateException("TDengine down")).when(writer).insertBatch(anyList());

        consumer.onTelemetry(rawMessages(42L), channel);

        verify(writer, times(3)).insertBatch(anyList());
        verify(channel).basicNack(42L, true, false);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(publisher, never()).publish(eq("robot.status"), anyMap());
    }

    @Test
    void retriesThenSucceedsAcksAndPublishesStatus() throws Exception {
        TdengineWriter writer = mock(TdengineWriter.class);
        RobotMapper robotMapper = mock(RobotMapper.class);
        EventPublisher publisher = mock(EventPublisher.class);
        Channel channel = mock(Channel.class);
        TelemetryConsumer consumer = new TelemetryConsumer(writer, robotMapper, publisher,
                converterReturning(message()));
        doThrow(new IllegalStateException("temporary")).doNothing().when(writer).insertBatch(anyList());
        when(robotMapper.update(isNull(), any())).thenReturn(1);

        consumer.onTelemetry(rawMessages(42L), channel);

        verify(writer, times(2)).insertBatch(anyList());
        verify(channel).basicAck(42L, true);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
        verify(publisher).publish(eq("robot.status"), anyMap());
    }

    @Test
    void nacksMalformedBatchWithoutProcessing() throws Exception {
        TdengineWriter writer = mock(TdengineWriter.class);
        RobotMapper robotMapper = mock(RobotMapper.class);
        EventPublisher publisher = mock(EventPublisher.class);
        Channel channel = mock(Channel.class);
        MessageConverter converter = mock(MessageConverter.class);
        when(converter.fromMessage(any(Message.class))).thenReturn("unexpected");
        TelemetryConsumer consumer = new TelemetryConsumer(writer, robotMapper, publisher, converter);

        consumer.onTelemetry(rawMessages(43L), channel);

        verify(writer, never()).insertBatch(anyList());
        verify(channel).basicNack(43L, true, false);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }
}
