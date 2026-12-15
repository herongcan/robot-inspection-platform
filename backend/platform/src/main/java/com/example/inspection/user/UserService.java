package com.example.inspection.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.rbac.entity.SysRole;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysRoleMapper;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.user.dto.ResetPasswordRequest;
import com.example.inspection.user.dto.UserCreateRequest;
import com.example.inspection.user.dto.UserUpdateRequest;
import com.example.inspection.user.dto.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;

    public PageResult<UserVO> list(long page, long size, String keyword, String role, Integer status) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getDisplayName, keyword));
        }
        if (StringUtils.hasText(role)) {
            SysRole target = findRole(role);
            if (target == null) {
                return PageResult.of(List.of(), 0, page, size);
            }
            wrapper.eq(SysUser::getRoleId, target.getId());
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        wrapper.orderByDesc(SysUser::getCreatedAt);
        Page<SysUser> result = userMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        Map<Long, String> roleCodes = roleMapper.selectList(new LambdaQueryWrapper<SysRole>())
                .stream().collect(Collectors.toMap(SysRole::getId, SysRole::getCode));
        List<UserVO> list = result.getRecords().stream()
                .map(user -> toVO(user, roleCodes.get(user.getRoleId())))
                .toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Transactional
    public UserVO create(UserCreateRequest request) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.username()));
        if (exists != null && exists > 0) {
            throw BusinessException.conflict("用户名已存在");
        }
        SysRole role = requireRole(request.role());
        SysUser user = new SysUser();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName());
        user.setRoleId(role.getId());
        user.setStatus(1);
        userMapper.insert(user);
        return toVO(userMapper.selectById(user.getId()), role.getCode());
    }

    @Transactional
    public UserVO update(Long id, UserUpdateRequest request, Long currentUserId) {
        SysUser user = requireUser(id);
        SysRole newRole = requireRole(request.role());
        SysRole adminRole = findRole("ADMIN");
        if (user.getId().equals(currentUserId) && request.status() == 0) {
            throw BusinessException.conflict("不能停用自己");
        }
        boolean currentlyEnabledAdmin = adminRole != null
                && adminRole.getId().equals(user.getRoleId())
                && user.getStatus() != null && user.getStatus() == 1;
        boolean staysEnabledAdmin = adminRole != null
                && adminRole.getId().equals(newRole.getId())
                && request.status() == 1;
        if (currentlyEnabledAdmin && !staysEnabledAdmin) {
            Long enabledAdmins = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRoleId, adminRole.getId())
                    .eq(SysUser::getStatus, 1));
            if (enabledAdmins == null || enabledAdmins <= 1) {
                throw BusinessException.conflict("不能停用或降级最后一个启用的管理员");
            }
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setDisplayName(request.displayName());
        update.setRoleId(newRole.getId());
        update.setStatus(request.status());
        userMapper.updateById(update);
        return toVO(userMapper.selectById(id), newRole.getCode());
    }

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest request) {
        requireUser(id);
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(request.newPassword()));
        userMapper.updateById(update);
    }

    @Transactional
    public void delete(Long id, Long currentUserId) {
        SysUser user = requireUser(id);
        if (user.getId().equals(currentUserId)) {
            throw BusinessException.conflict("不能删除自己");
        }
        SysRole adminRole = findRole("ADMIN");
        if (adminRole != null && adminRole.getId().equals(user.getRoleId())
                && user.getStatus() != null && user.getStatus() == 1) {
            Long enabledAdmins = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRoleId, adminRole.getId())
                    .eq(SysUser::getStatus, 1));
            if (enabledAdmins == null || enabledAdmins <= 1) {
                throw BusinessException.conflict("不能删除最后一个启用的管理员");
            }
        }
        try {
            userMapper.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("用户存在关联记录，无法删除，建议禁用");
        }
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return user;
    }

    private SysRole findRole(String code) {
        return roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, code));
    }

    private SysRole requireRole(String code) {
        SysRole role = findRole(code);
        if (role == null) {
            throw BusinessException.badRequest("角色不合法，仅支持 ADMIN / OPERATOR");
        }
        return role;
    }

    private UserVO toVO(SysUser user, String roleCode) {
        return new UserVO(user.getId(), user.getUsername(), user.getDisplayName(), roleCode,
                user.getStatus(), user.getLastLoginAt(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
