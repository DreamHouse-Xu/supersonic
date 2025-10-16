package com.tencent.supersonic.headless.api.pojo.response;

import com.tencent.supersonic.common.pojo.enums.DataTypeEnums;
import com.tencent.supersonic.headless.api.pojo.DimValueMap;
import com.tencent.supersonic.headless.api.pojo.DimensionTimeTypeParams;
import com.tencent.supersonic.headless.api.pojo.SchemaItem;
import com.tencent.supersonic.headless.api.pojo.enums.DimensionType;
import lombok.Data;
import lombok.ToString;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@ToString(callSuper = true)
public class DimensionResp extends SchemaItem {

    private Long modelId;

    // 通过对应数据模型获取对应的主题域id
    private Long domainId;

    //维度类型:categorical, time, partition_time, primary_key, foreign_key
    private DimensionType type;

    private DimensionTimeTypeParams typeParams;

    //语义类型::CATEGORY, ID, DATE, NUMBER
    private String semanticType;
    //数据类型
    private DataTypeEnums dataType;
    //数据库中默认是bizName 这里是维度表达式
    private String expr;

    // 以下是来自数据模型
    private String modelName;
    private String modelBizName;
    private String modelFilterSql;   //对应模型记录的filter_sql字段


    private String alias;

    // 对应default_value字段
    private List<String> defaultValues;
    // 对应dim_value_maps字段  见DimValueAspect
    private List<DimValueMap> dimValueMaps;


    // 默认为0
    private int isTag;


    private Map<String, Object> ext = new HashMap<>();

    public boolean isTimeDimension() {
        return DimensionType.isTimeDimension(type);
    }

    public boolean isPartitionTime() {
        return DimensionType.isPartitionTime(type);
    }
}
