package com.example.inspection.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.inspection.rbac.entity.SysPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysPermissionMapper extends BaseMapper<SysPermission> {

    @Select("""
            SELECT p.id, p.code, p.name, p.type, p.remark, p.created_at, p.updated_at
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            WHERE rp.role_id = #{roleId}
            ORDER BY p.id
            """)
    List<SysPermission> selectByRoleId(@Param("roleId") Long roleId);
}
