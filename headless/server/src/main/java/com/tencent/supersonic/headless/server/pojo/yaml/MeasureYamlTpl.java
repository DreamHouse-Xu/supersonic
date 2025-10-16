package com.tencent.supersonic.headless.server.pojo.yaml;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 数据模型详情中的measures数组元素
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MeasureYamlTpl {
    // 等于bizName
    private String name;

    private String agg;

    private String expr;

    private String constraint;

    private String alias;

    private String createMetric;
}
