package com.example.inspection.result.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_image")
public class InspectionImage {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long resultId;
    private String filePath;
    private String contentType;
    private Integer fileSize;
    private LocalDateTime capturedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
