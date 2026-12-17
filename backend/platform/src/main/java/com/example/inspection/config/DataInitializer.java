package com.example.inspection.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.plan.entity.InspectionPlan;
import com.example.inspection.plan.mapper.InspectionPlanMapper;
import com.example.inspection.rbac.entity.SysPermission;
import com.example.inspection.rbac.entity.SysRole;
import com.example.inspection.rbac.entity.SysRolePermission;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysPermissionMapper;
import com.example.inspection.rbac.mapper.SysRoleMapper;
import com.example.inspection.rbac.mapper.SysRolePermissionMapper;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.route.mapper.RoutePointMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 初始化 RBAC 角色、权限、默认演示账号以及演示数据。
 * 幂等：仅当对应记录不存在时才创建。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    /** 系统权限清单：权限码 + 权限名称 */
    private static final List<String[]> PERMISSIONS = List.of(
            new String[]{"user:manage", "用户管理"},
            new String[]{"robot:read", "机器人查看"},
            new String[]{"robot:write", "机器人配置"},
            new String[]{"robot:command", "机器人指令下发"},
            new String[]{"point:read", "点位查看"},
            new String[]{"point:write", "点位配置"},
            new String[]{"route:read", "路线查看"},
            new String[]{"route:write", "路线配置"},
            new String[]{"task:read", "任务查看"},
            new String[]{"task:write", "任务创建与取消"},
            new String[]{"result:read", "巡检结果查看"},
            new String[]{"alarm:read", "告警查看"},
            new String[]{"alarm:write", "告警处理"},
            new String[]{"dashboard:read", "仪表盘查看"},
            new String[]{"monitor:read", "实时监控查看"},
            new String[]{"report:export", "报表导出"}
    );

    /** 操作员角色默认拥有的权限码 */
    private static final List<String> OPERATOR_PERMISSIONS = List.of(
            "robot:read", "robot:command",
            "point:read", "route:read",
            "task:read", "task:write",
            "result:read",
            "alarm:read", "alarm:write",
            "dashboard:read", "monitor:read", "report:export"
    );

    /** 管理员角色默认拥有的权限码（全部权限） */
    private static final List<String> ADMIN_PERMISSIONS = PERMISSIONS.stream()
            .map(p -> p[0])
            .toList();

    /** 角色 Mapper */
    private final SysRoleMapper roleMapper;
    /** 权限 Mapper */
    private final SysPermissionMapper permissionMapper;
    /** 角色权限关联 Mapper */
    private final SysRolePermissionMapper rolePermissionMapper;
    /** 用户 Mapper */
    private final SysUserMapper userMapper;
    /** 密码加密器 */
    private final PasswordEncoder passwordEncoder;
    /** 机器人 Mapper */
    private final RobotMapper robotMapper;
    /** 巡检点位 Mapper */
    private final InspectionPointMapper pointMapper;
    /** 巡检路线 Mapper */
    private final InspectionRouteMapper routeMapper;
    /** 路线点位关联 Mapper */
    private final RoutePointMapper routePointMapper;
    /** 巡检计划 Mapper */
    private final InspectionPlanMapper planMapper;

    /** 是否初始化演示数据 */
    @Value("${app.demo-data:true}")
    private boolean demoData;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, Long> roleIds = seedRoles();
        Map<String, Long> permissionIds = seedPermissions();
        seedRolePermissions(roleIds, permissionIds);
        seedUsers(roleIds);
        seedDemoData();
        log.info("RBAC 与默认用户初始化完成（角色={}，权限={}）",
                roleIds.size(), permissionIds.size());
    }

    private Map<String, Long> seedRoles() {
        Map<String, Long> roleIds = new HashMap<>();
        String[][] roles = {{"ADMIN", "管理员"}, {"OPERATOR", "操作员"}};
        for (String[] item : roles) {
            SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getCode, item[0]));
            if (role == null) {
                role = new SysRole();
                role.setCode(item[0]);
                role.setName(item[1]);
                roleMapper.insert(role);
            }
            roleIds.put(role.getCode(), role.getId());
        }
        return roleIds;
    }

    private Map<String, Long> seedPermissions() {
        Map<String, Long> permissionIds = new HashMap<>();
        for (String[] item : PERMISSIONS) {
            SysPermission permission = permissionMapper.selectOne(new LambdaQueryWrapper<SysPermission>()
                    .eq(SysPermission::getCode, item[0]));
            if (permission == null) {
                permission = new SysPermission();
                permission.setCode(item[0]);
                permission.setName(item[1]);
                permission.setType("API");
                permissionMapper.insert(permission);
            }
            permissionIds.put(permission.getCode(), permission.getId());
        }
        return permissionIds;
    }

    private void seedRolePermissions(Map<String, Long> roleIds, Map<String, Long> permissionIds) {
        Map<String, List<String>> rolePermissions = Map.of(
                "ADMIN", ADMIN_PERMISSIONS,
                "OPERATOR", OPERATOR_PERMISSIONS
        );
        rolePermissions.forEach((roleCode, codes) -> {
            Long roleId = roleIds.get(roleCode);
            for (String code : codes) {
                Long permissionId = permissionIds.get(code);
                if (roleId == null || permissionId == null) {
                    continue;
                }
                Long count = rolePermissionMapper.selectCount(new LambdaQueryWrapper<SysRolePermission>()
                        .eq(SysRolePermission::getRoleId, roleId)
                        .eq(SysRolePermission::getPermissionId, permissionId));
                if (count == null || count == 0) {
                    SysRolePermission relation = new SysRolePermission();
                    relation.setRoleId(roleId);
                    relation.setPermissionId(permissionId);
                    rolePermissionMapper.insert(relation);
                }
            }
        });
    }

    private void seedUsers(Map<String, Long> roleIds) {
        createUserIfAbsent("admin", "admin123", "系统管理员", roleIds.get("ADMIN"));
        createUserIfAbsent("operator", "operator123", "巡检操作员", roleIds.get("OPERATOR"));
    }

    private void createUserIfAbsent(String username, String rawPassword, String displayName, Long roleId) {
        SysUser existing = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (existing != null) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setDisplayName(displayName);
        user.setRoleId(roleId);
        user.setStatus(1);
        userMapper.insert(user);
    }

    private void seedDemoData() {
        if (!demoData) {
            return;
        }
        Long robotCount = robotMapper.selectCount(new LambdaQueryWrapper<>());
        if (robotCount != null && robotCount > 0) {
            return;
        }
        createRobot("RBT-001", "巡检机器人1号", "RIP-X1", "MQTT");
        createRobot("RBT-002", "巡检机器人2号", "RIP-X1", "TCP");
        InspectionPoint temp = createPoint("P-TEMP-01", "1号主变温度", "表计读数", "NUMBER", "℃",
                new BigDecimal("0"), new BigDecimal("80"), new BigDecimal("0"), new BigDecimal("100"),
                null, 1, "20", "30");
        InspectionPoint humidity = createPoint("P-HUM-01", "主控室湿度", "温湿度", "NUMBER", "%",
                new BigDecimal("40"), new BigDecimal("70"), new BigDecimal("20"), new BigDecimal("85"),
                null, 0, "50", "20");
        InspectionPoint door = createPoint("P-DOOR-01", "1号柜门", "设备状态", "BOOLEAN", null,
                null, null, null, null, 0, 1, "40", "60");
        InspectionPoint light = createPoint("P-LIGHT-01", "2号柜指示灯", "设备状态", "BOOLEAN", null,
                null, null, null, null, 1, 1, "75", "65");

        InspectionRoute route1 = createRoute("主变区域路线", "主变区域例行巡检");
        createRoutePoint(route1.getId(), temp.getId(), 1, 3);
        createRoutePoint(route1.getId(), door.getId(), 2, 5);
        InspectionRoute route2 = createRoute("开关柜路线", "开关柜区域例行巡检");
        createRoutePoint(route2.getId(), humidity.getId(), 1, 3);
        createRoutePoint(route2.getId(), light.getId(), 2, 4);
        createDemoPlan(route1);
        log.info("演示数据已创建：2 台机器人、4 个点位、2 条路线、1 个巡检计划");
    }

    private void createDemoPlan(InspectionRoute route) {
        InspectionPlan existing = planMapper.selectOne(new LambdaQueryWrapper<InspectionPlan>()
                .eq(InspectionPlan::getName, "每日例行巡检"));
        if (existing != null) {
            return;
        }
        SysUser admin = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, "admin"));
        if (admin == null) {
            return;
        }
        InspectionPlan plan = new InspectionPlan();
        plan.setName("每日例行巡检");
        plan.setRouteId(route.getId());
        plan.setCron("0 0 9 * * *");
        plan.setEnabled(1);
        plan.setNextFireAt(CronExpression.parse(plan.getCron()).next(LocalDateTime.now()));
        plan.setCreatedBy(admin.getId());
        planMapper.insert(plan);
    }

    private void createRobot(String code, String name, String model, String protocol) {
        Robot robot = new Robot();
        robot.setCode(code);
        robot.setName(name);
        robot.setModel(model);
        robot.setProtocol(protocol);
        robot.setAccessToken(UUID.randomUUID().toString().replace("-", ""));
        robot.setEnabled(1);
        robot.setStatus("OFFLINE");
        robot.setBattery(100);
        robot.setPositionX(BigDecimal.valueOf(50));
        robot.setPositionY(BigDecimal.valueOf(50));
        robotMapper.insert(robot);
    }

    private InspectionPoint createPoint(String code, String name, String pointType, String valueType, String unit,
                                        BigDecimal normalMin, BigDecimal normalMax, BigDecimal criticalMin,
                                        BigDecimal criticalMax, Integer expectedValue, int captureImage,
                                        String positionX, String positionY) {
        InspectionPoint point = new InspectionPoint();
        point.setCode(code);
        point.setName(name);
        point.setPointType(pointType);
        point.setValueType(valueType);
        point.setUnit(unit);
        point.setNormalMin(normalMin);
        point.setNormalMax(normalMax);
        point.setCriticalMin(criticalMin);
        point.setCriticalMax(criticalMax);
        point.setExpectedValue(expectedValue);
        point.setCaptureImage(captureImage);
        point.setPositionX(new BigDecimal(positionX));
        point.setPositionY(new BigDecimal(positionY));
        point.setEnabled(1);
        pointMapper.insert(point);
        return point;
    }

    private InspectionRoute createRoute(String name, String description) {
        InspectionRoute route = new InspectionRoute();
        route.setName(name);
        route.setDescription(description);
        route.setEnabled(1);
        routeMapper.insert(route);
        return route;
    }

    private void createRoutePoint(Long routeId, Long pointId, int seq, int dwellSeconds) {
        RoutePoint routePoint = new RoutePoint();
        routePoint.setRouteId(routeId);
        routePoint.setPointId(pointId);
        routePoint.setSeq(seq);
        routePoint.setDwellSeconds(dwellSeconds);
        routePointMapper.insert(routePoint);
    }
}
