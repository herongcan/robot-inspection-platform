package com.example.inspection.point.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.inspection.point.entity.InspectionPoint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface InspectionPointMapper extends BaseMapper<InspectionPoint> {

    @Select("SELECT DISTINCT point_type FROM inspection_point WHERE point_type IS NOT NULL ORDER BY point_type")
    List<String> selectDistinctPointTypes();
}
