package com.tencent.supersonic.headless.api.pojo.response;

import com.google.common.collect.Sets;
import lombok.Data;
import lombok.ToString;

import java.util.Set;

@Data
@ToString(callSuper = true)
public class MetricSchemaResp extends MetricResp {

    private Long useCnt = 0L;
    // 针对当前指标 表达式内的字段进行收集,见:MetricExpressionParser
    private Set<String> fields = Sets.newHashSet();

    @Override
    public boolean equals(Object o) {
        return super.equals(o);
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

}
