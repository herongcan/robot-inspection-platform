package com.example.inspection.result.dto;

import com.example.inspection.task.dto.ImageVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class ResultDetailVO extends ResultVO {

    private List<ImageVO> images;
}
