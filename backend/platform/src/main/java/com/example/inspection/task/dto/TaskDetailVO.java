package com.example.inspection.task.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class TaskDetailVO extends TaskVO {

    private String remark;
    private List<ResultItemVO> results;
}
