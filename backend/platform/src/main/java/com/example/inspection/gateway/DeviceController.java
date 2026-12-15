package com.example.inspection.gateway;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.gateway.dto.DeviceTaskEnvelope;
import com.example.inspection.gateway.dto.HeartbeatRequest;
import com.example.inspection.gateway.dto.HeartbeatResponse;
import com.example.inspection.gateway.dto.ImageUploadResponse;
import com.example.inspection.gateway.dto.ResultReportRequest;
import com.example.inspection.pipeline.dto.ResultReportResponse;
import com.example.inspection.robot.entity.Robot;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/device")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceGatewayService deviceGatewayService;

    @PostMapping("/heartbeat")
    public ApiResponse<HeartbeatResponse> heartbeat(
            @RequestAttribute(DeviceAuthInterceptor.ATTR_ROBOT) Robot robot,
            @Valid @RequestBody HeartbeatRequest request) {
        LocalDateTime serverTime = deviceGatewayService.heartbeat(robot, request);
        return ApiResponse.ok(new HeartbeatResponse(serverTime));
    }

    @GetMapping("/tasks/current")
    public ApiResponse<DeviceTaskEnvelope> currentTask(
            @RequestAttribute(DeviceAuthInterceptor.ATTR_ROBOT) Robot robot) {
        return ApiResponse.ok(deviceGatewayService.currentTask(robot));
    }

    @PostMapping("/tasks/{taskId}/results")
    public ApiResponse<ResultReportResponse> reportResult(
            @RequestAttribute(DeviceAuthInterceptor.ATTR_ROBOT) Robot robot,
            @PathVariable Long taskId,
            @Valid @RequestBody ResultReportRequest request) {
        return ApiResponse.ok(deviceGatewayService.reportResult(robot, taskId, request));
    }

    @PostMapping("/tasks/{taskId}/results/{seq}/images")
    public ApiResponse<ImageUploadResponse> uploadImage(
            @RequestAttribute(DeviceAuthInterceptor.ATTR_ROBOT) Robot robot,
            @PathVariable Long taskId,
            @PathVariable Long seq,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(deviceGatewayService.uploadImage(robot, taskId, seq, file));
    }
}
