package com.tencent.supersonic.headless.api.pojo.response;

import com.google.common.collect.Lists;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DataSetSchemaResp extends DataSetResp {

    private String databaseType;
    private String databaseVersion;
    // 当前数据集 所有不同数据模型下的指标列表
    private List<MetricSchemaResp> metrics = Lists.newArrayList();
    // 当前数据集 所有不同数据模型下的维度列表
    private List<DimSchemaResp> dimensions = Lists.newArrayList();
    // 当前数据集 所有不同数据模型列表
    private List<ModelResp> modelResps = Lists.newArrayList();
    // 当前数据集 下主题的所有专业术语列表
    private List<TermResp> termResps = Lists.newArrayList();

}
