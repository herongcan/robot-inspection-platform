package com.example.inspection.gateway.protocol;

import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.common.BusinessException;
import com.example.inspection.robot.entity.Robot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeviceAdapterRegistryTest {

    private static DeviceProtocolAdapter adapter(String protocol) {
        return new DeviceProtocolAdapter() {
            @Override
            public String protocol() {
                return protocol;
            }

            @Override
            public void sendCommand(Robot robot, DeviceCommand command) {
            }
        };
    }

    @Test
    void selectsAdapterByRobotProtocol() {
        DeviceProtocolAdapter mqtt = adapter("MQTT");
        DeviceProtocolAdapter http = adapter("HTTP");
        DeviceProtocolAdapter tcp = adapter("TCP");
        DeviceAdapterRegistry registry = new DeviceAdapterRegistry(List.of(mqtt, http, tcp));

        assertSame(mqtt, registry.get("MQTT"));
        assertSame(http, registry.get("http"));
        assertSame(tcp, registry.get(" TCP "));
        assertSame(mqtt, registry.get(null));
        assertEquals(Set.of("MQTT", "HTTP", "TCP"), registry.supportedProtocols());
    }

    @Test
    void unknownProtocolIsRejected() {
        DeviceAdapterRegistry registry = new DeviceAdapterRegistry(List.of(adapter("MQTT")));
        assertThrows(BusinessException.class, () -> registry.get("MODBUS"));
    }
}
