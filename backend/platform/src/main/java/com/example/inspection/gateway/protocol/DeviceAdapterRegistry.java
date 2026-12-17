package com.example.inspection.gateway.protocol;

import com.example.inspection.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 策略注册表：根据机器人配置的协议选择对应的 {@link DeviceProtocolAdapter}。
 * 新增厂商协议只需增加一个适配器 Bean，无需修改 CommandService 或领域服务。
 */
@Slf4j
@Component
public class DeviceAdapterRegistry {

    private final Map<String, DeviceProtocolAdapter> adapters;

    public DeviceAdapterRegistry(List<DeviceProtocolAdapter> adapterList) {
        this.adapters = adapterList.stream()
                .collect(Collectors.toUnmodifiableMap(
                        adapter -> adapter.protocol().toUpperCase(),
                        Function.identity()));
        log.info("设备协议适配器已注册：{}", adapters.keySet());
    }

    public DeviceProtocolAdapter get(String protocol) {
        String key = protocol == null || protocol.isBlank() ? "MQTT" : protocol.trim().toUpperCase();
        DeviceProtocolAdapter adapter = adapters.get(key);
        if (adapter == null) {
            throw BusinessException.badRequest("不支持的设备协议: " + protocol);
        }
        return adapter;
    }

    public Set<String> supportedProtocols() {
        return adapters.keySet();
    }
}
