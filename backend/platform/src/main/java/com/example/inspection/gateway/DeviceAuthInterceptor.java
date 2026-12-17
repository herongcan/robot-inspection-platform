package com.example.inspection.gateway;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 设备侧鉴权（作用于 /api/device/**）：将 X-Device-Token 解析为启用的机器人，
 * 并存入请求属性。
 */
@Component
@RequiredArgsConstructor
public class DeviceAuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_ROBOT = "deviceRobot";
    public static final String HEADER_TOKEN = "X-Device-Token";

    private final RobotMapper robotMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String token = request.getHeader(HEADER_TOKEN);
        if (!StringUtils.hasText(token)) {
            throw BusinessException.unauthorized("设备令牌无效");
        }
        Robot robot = robotMapper.selectOne(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getAccessToken, token.trim()));
        if (robot == null) {
            throw BusinessException.unauthorized("设备令牌无效");
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            throw BusinessException.forbidden("机器人已停用");
        }
        request.setAttribute(ATTR_ROBOT, robot);
        return true;
    }
}
