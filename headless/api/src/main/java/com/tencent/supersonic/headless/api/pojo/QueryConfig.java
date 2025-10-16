package com.tencent.supersonic.headless.api.pojo;

import lombok.Data;

import java.io.Serializable;

@Data
public class QueryConfig implements Serializable {
    // 在语义解析阶段,这里数据集下的默认值配置`timeDefaultConfig`会影响dateConfig的填充;见:DetailSemanticQuery.fillParseInfo
    private DetailTypeDefaultConfig detailTypeDefaultConfig = new DetailTypeDefaultConfig();
    // 在语义解析阶段,这里数据集下的默认值配置`timeDefaultConfig`会影响dateConfig的填充;见:MetricSemanticQuery.fillParseInfo
    private AggregateTypeDefaultConfig aggregateTypeDefaultConfig = new AggregateTypeDefaultConfig();
}
