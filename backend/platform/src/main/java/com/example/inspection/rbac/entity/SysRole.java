package com.example.inspection.rbac.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_role")
public class SysRole {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 角色编码：ADMIN / OPERATOR */
    private String code;
    /** 角色名称 */
    private String name;
    /** 备注 */
    private String remark;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
