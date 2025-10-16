package com.tencent.supersonic.headless.api.pojo.response;

import com.google.common.collect.Lists;
import com.tencent.supersonic.headless.api.pojo.DataSetDetail;
import com.tencent.supersonic.headless.api.pojo.DataSetModelConfig;
import com.tencent.supersonic.headless.api.pojo.QueryConfig;
import com.tencent.supersonic.headless.api.pojo.SchemaItem;
import lombok.Data;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Data
public class DataSetResp extends SchemaItem {

    private Long domainId;
    /**
     * 数据集详情
     * {
     *       "dataSetModelConfigs": [{
     *         "dimensions": [1, 2], //维度id
     *         "id": 1,     //模型id
     *         "includesAll": false,//默认值,暂时不知道是什么含义
     *         "metrics": [] //指标id
     *       }, {
     *         "dimensions": [3, 4],
     *         "id": 2,
     *         "includesAll": false,
     *         "metrics": [2, 3, 4]
     *       }, {
     *         "dimensions": [5, 6, 7],
     *         "id": 3,
     *         "includesAll": false,
     *         "metrics": [1]
     *       }]
     * }
     */
    private DataSetDetail dataSetDetail;

    /**
     * {
     *         "aggregateTypeDefaultConfig": {
     *           "limit": 200,
     *           "timeDefaultConfig": {
     *             "period": "DAY",
     *             "timeMode": "RECENT",
     *             "unit": 7
     *           }
     *         },
     *         "detailTypeDefaultConfig": {
     *           "limit": 500,
     *           "timeDefaultConfig": {
     *             "period": "DAY",
     *             "timeMode": "LAST",
     *             "unit": 1
     *           }
     *         }
     *       }
     */
    private QueryConfig queryConfig = new QueryConfig();

    private String alias;

    private String filterSql;

    private List<String> admins = new ArrayList<>();

    private List<String> adminOrgs = new ArrayList<>();



    public List<Long> metricIds() {
        return getDataSetModelConfigs().stream().map(DataSetModelConfig::getMetrics)
                .flatMap(Collection::stream).collect(Collectors.toList());
    }

    public List<Long> dimensionIds() {
        return getDataSetModelConfigs().stream().map(DataSetModelConfig::getDimensions)
                .flatMap(Collection::stream).collect(Collectors.toList());
    }

    public List<Long> getAllModels() {
        return getDataSetModelConfigs().stream().map(DataSetModelConfig::getId)
                .collect(Collectors.toList());
    }

    public List<Long> getAllIncludeAllModels() {
        return getDataSetModelConfigs().stream().filter(DataSetModelConfig::getIncludesAll)
                .map(DataSetModelConfig::getId).collect(Collectors.toList());
    }

    private List<DataSetModelConfig> getDataSetModelConfigs() {
        if (dataSetDetail == null
                || CollectionUtils.isEmpty(dataSetDetail.getDataSetModelConfigs())) {
            return Lists.newArrayList();
        }
        return dataSetDetail.getDataSetModelConfigs();
    }
}
