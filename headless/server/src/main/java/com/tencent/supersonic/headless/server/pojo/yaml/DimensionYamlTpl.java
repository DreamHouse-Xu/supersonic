package com.tencent.supersonic.headless.server.pojo.yaml;

import com.tencent.supersonic.common.pojo.enums.DataTypeEnums;
import com.tencent.supersonic.headless.api.pojo.DimensionTimeTypeParams;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 数据模型详情中的dimensions数组元素
 */
@Data
public class DimensionYamlTpl {
    // 对应bizName
    private String name;

    private String bizName;
     // 创建用户
    private String owners;
    //维度类型
    private String type;
    //对于DataModelYamlTpl 中的 DimensionYamlTpl: 数据库中表达式为空,则通过bizName设置
    private String expr;

    private DimensionTimeTypeParams typeParams;

    private DataTypeEnums dataType;

    private List<String> defaultValues;

    private Map<String, Object> ext;
}
