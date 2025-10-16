package com.tencent.supersonic.headless.server.pojo.yaml;

import com.tencent.supersonic.headless.api.pojo.Field;
import com.tencent.supersonic.headless.api.pojo.enums.ModelSourceType;
import lombok.Data;

import java.util.List;

@Data
public class DataModelYamlTpl {

    // 数据模型id
    private Long id;
    // 数据模型名称 被赋予 bizName值
    private String name;
    // 数据源id
    private Long sourceId;

    // 数据模型database_id 对应的数据源类型
    private String type;
    // 数据模型详情中的sqlQuery值
    private String sqlQuery;
    // 数据模型详情中的tableQuery值
    private String tableQuery;

    // 数据模型详情中的identifiers转换构建
    private List<IdentifyYamlTpl> identifiers;
    // 数据模型详情中的dimensions数组转换构建
    private List<DimensionYamlTpl> dimensions;
    // 数据模型详情中的measures 度量数组转换构建
    private List<MeasureYamlTpl> measures;
    //数据模型详情中的fields数组
    private List<Field> fields;

    private ModelSourceType modelSourceTypeEnum;
}
