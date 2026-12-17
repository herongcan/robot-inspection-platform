package com.example.inspection.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_route")
public class InspectionRoute {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 路线名称 */
    private String name;
    /** 路线描述 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    /** 是否启用：1 启用 0 停用 */
    private Integer enabled;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
