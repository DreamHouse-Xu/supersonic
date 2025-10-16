package com.tencent.supersonic.headless.core.pojo;

import com.tencent.supersonic.common.pojo.enums.EngineType;
import com.tencent.supersonic.headless.api.pojo.response.DatabaseResp;
import com.tencent.supersonic.headless.api.pojo.response.DimSchemaResp;
import com.tencent.supersonic.headless.api.pojo.response.MetricSchemaResp;
import com.tencent.supersonic.headless.api.pojo.response.ModelResp;
import lombok.Data;

import java.util.*;
import java.util.stream.Collectors;

/**
 * An ontology comprises a group of data models that can be joined together either in star schema or
 * snowflake schema.
 */
@Data
public class Ontology {

    private DatabaseResp database;
    // 数据模型的bizName 与 数据模型(内部的数据模型详情中的identifiers、dimensions、measures列表元素中的name被设置成bizName对应的值) 映射关系
    private Map<String, ModelResp> modelMap = new HashMap<>();
    // 数据模型bizName 与 指标列表 映射关系
    private Map<String, List<MetricSchemaResp>> metricMap = new HashMap<>();
    // 数据模型bizName 与 维度列表 映射关系
    private Map<String, List<DimSchemaResp>> dimensionMap = new HashMap<>();
    // 数据模型之间的关联关系
    private List<JoinRelation> joinRelations;

    public List<MetricSchemaResp> getMetrics() {
        return metricMap.values().stream().flatMap(Collection::stream).collect(Collectors.toList());
    }

    public List<DimSchemaResp> getDimensions() {
        return dimensionMap.values().stream().flatMap(Collection::stream)
                .collect(Collectors.toList());
    }

    public EngineType getDatabaseType() {
        if (Objects.nonNull(database)) {
            return EngineType.fromString(database.getType().toUpperCase());
        }
        return null;
    }

    public String getDatabaseVersion() {
        if (Objects.nonNull(database)) {
            return database.getVersion();
        }
        return null;
    }

}
