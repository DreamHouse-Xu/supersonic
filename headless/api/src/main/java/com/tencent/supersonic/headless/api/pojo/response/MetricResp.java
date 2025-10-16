package com.tencent.supersonic.headless.api.pojo.response;

import com.google.common.collect.Lists;
import com.tencent.supersonic.common.pojo.DataFormat;
import com.tencent.supersonic.headless.api.pojo.*;
import com.tencent.supersonic.headless.api.pojo.enums.MetricDefineType;
import com.tencent.supersonic.headless.api.pojo.enums.MetricType;
import lombok.Data;
import lombok.ToString;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Data
@ToString(callSuper = true)
public class MetricResp extends SchemaItem {

    private Long modelId;

    // 以下是数据模型设置的值
    private Long domainId;
    private String modelBizName;
    private String modelName;
    private boolean containsPartitionDimensions;// 对应模型中的详情是否存在维度类型为==DimensionType.partition_time的维度
    private String defaultAgg;// 如果指标定义类型是:MEASURE,则取数据模型详情中度量列表对应的agg值

    // ATOMIC DERIVED
    private String type;

    private String dataFormatType;

    private DataFormat dataFormat;

    private String alias;

    private List<String> classifications;

    /**
     * {
     *         "drillDownDimensions": [{。 -- 关联`用户部门`数据模型的`部门`维度记录?????
     *           "dimensionId": 1,
     *           "inheritedFromModel": false,
     *           "necessary": false
     *         }]
     *       }
     */
    private RelateDimension relateDimension;

    private boolean hasAdminRes = false;

    private Boolean isCollect;

    private Map<String, Object> ext = new HashMap<>();

    private MetricDefineType metricDefineType = MetricDefineType.MEASURE;

    private MetricDefineByMeasureParams metricDefineByMeasureParams;

    private MetricDefineByFieldParams metricDefineByFieldParams;

    private MetricDefineByMetricParams metricDefineByMetricParams;

    private int isTag;

    private Integer isPublish;

    private double similarity;




    public void setMetricDefinition(MetricDefineType type, MetricDefineParams params) {
        if (MetricDefineType.MEASURE.equals(type)) {
            assert params instanceof MetricDefineByMeasureParams;
            metricDefineByMeasureParams = (MetricDefineByMeasureParams) params;
        } else if (MetricDefineType.FIELD.equals(type)) {
            assert params instanceof MetricDefineByFieldParams;
            metricDefineByFieldParams = (MetricDefineByFieldParams) params;
        } else if (MetricDefineType.METRIC.equals(type)) {
            assert params instanceof MetricDefineByMetricParams;
            metricDefineByMetricParams = (MetricDefineByMetricParams) params;
        }
    }

    public void setClassifications(String tag) {
        if (StringUtils.isBlank(tag)) {
            classifications = Lists.newArrayList();
        } else {
            classifications = Arrays.asList(tag.split(","));
        }
    }

    public String getRelaDimensionIdKey() {
        if (relateDimension == null
                || CollectionUtils.isEmpty(relateDimension.getDrillDownDimensions())) {
            return "";
        }
        return relateDimension.getDrillDownDimensions().stream()
                .map(DrillDownDimension::getDimensionId).map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    public List<DrillDownDimension> getDrillDownDimensions() {
        if (relateDimension == null
                || CollectionUtils.isEmpty(relateDimension.getDrillDownDimensions())) {
            return Lists.newArrayList();
        }
        return relateDimension.getDrillDownDimensions();
    }

    public String getExpr() {
        if (MetricDefineType.MEASURE.equals(metricDefineType)) {
            return metricDefineByMeasureParams.getExpr();
        } else if (MetricDefineType.METRIC.equals(metricDefineType)) {
            return metricDefineByMetricParams.getExpr();
        } else if (MetricDefineType.FIELD.equals(metricDefineType)) {
            return metricDefineByFieldParams.getExpr();
        }
        return "";
    }

    public boolean isDerived() {
        return MetricType.isDerived(metricDefineType, metricDefineByMeasureParams);
    }
}
