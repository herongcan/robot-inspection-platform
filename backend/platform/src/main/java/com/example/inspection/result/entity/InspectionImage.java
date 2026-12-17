package com.example.inspection.result.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_image")
public class InspectionImage {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 关联任务结果行 ID */
    private Long resultId;
    /** 相对图片根目录的路径，如 20261215/xxx.png */
    private String filePath;
    /** 文件 MIME 类型 */
    private String contentType;
    /** 文件大小（字节） */
    private Integer fileSize;
    /** 图片拍摄时间 */
    private LocalDateTime capturedAt;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
