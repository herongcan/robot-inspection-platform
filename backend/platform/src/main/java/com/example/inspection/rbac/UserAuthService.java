package com.example.inspection.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.rbac.entity.SysPermission;
import com.example.inspection.rbac.entity.SysRole;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysPermissionMapper;
import com.example.inspection.rbac.mapper.SysRoleMapper;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserAuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;

    public LoginUser loadByUsername(String username) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        return user == null ? null : toLoginUser(user);
    }

    public LoginUser loadByUserId(Long id) {
        SysUser user = userMapper.selectById(id);
        return user == null ? null : toLoginUser(user);
    }

    private LoginUser toLoginUser(SysUser user) {
        SysRole role = roleMapper.selectById(user.getRoleId());
        List<GrantedAuthority> authorities = permissionMapper.selectByRoleId(user.getRoleId()).stream()
                .map(SysPermission::getCode)
                .map(code -> (GrantedAuthority) new SimpleGrantedAuthority(code))
                .toList();
        boolean enabled = user.getStatus() != null && user.getStatus() == 1;
        return new LoginUser(
                user.getId(),
                user.getUsername(),
                user.getPassword(),
                user.getDisplayName(),
                role != null ? role.getCode() : null,
                enabled,
                authorities,
                user.getLastLoginAt()
        );
    }
}
