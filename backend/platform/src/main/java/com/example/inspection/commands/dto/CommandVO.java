package com.example.inspection.commands.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CommandVO {

    private Long id;
    private String commandNo;
    private Long robotId;
    private String robotName;
    private String type;
    private String params;
    private String status;
    private String resultMessage;
    private Long createdBy;
    private String createdByName;
    private LocalDateTime sentAt;
    private LocalDateTime ackedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
