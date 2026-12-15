package com.example.inspection.auth;

import com.example.inspection.auth.dto.ChangePasswordRequest;
import com.example.inspection.auth.dto.LoginRequest;
import com.example.inspection.auth.dto.LoginResponse;
import com.example.inspection.auth.dto.UserInfo;
import com.example.inspection.common.BusinessException;
import com.example.inspection.rbac.UserAuthService;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.security.JwtUtil;
import com.example.inspection.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserAuthService userAuthService;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Transactional
    public LoginResponse login(LoginRequest request) {
        LoginUser user = userAuthService.loadByUsername(request.username());
        if (user == null || !passwordEncoder.matches(request.password(), user.getPassword())) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        if (!user.isEnabled()) {
            throw BusinessException.forbidden("账号已禁用");
        }
        LocalDateTime now = LocalDateTime.now();
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLastLoginAt(now);
        userMapper.updateById(update);
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());
        UserInfo info = new UserInfo(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getRole(), 1, now, user.permissionCodes());
        return new LoginResponse(token, info);
    }

    public UserInfo me(LoginUser user) {
        return new UserInfo(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getRole(), user.isEnabled() ? 1 : 0, user.getLastLoginAt(), user.permissionCodes());
    }

    @Transactional
    public void changePassword(LoginUser user, ChangePasswordRequest request) {
        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw BusinessException.conflict("原密码错误");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(request.newPassword()));
        userMapper.updateById(update);
    }
}
