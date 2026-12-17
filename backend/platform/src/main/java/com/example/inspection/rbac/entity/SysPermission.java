package com.example.inspection.rbac.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_permission")
public class SysPermission {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 权限码，如 robot:read */
    private String code;
    /** 权限名称 */
    private String name;
    /** 权限类型：MENU / BUTTON / API（MVP 预留） */
    private String type;
    /** 备注 */
    private String remark;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
