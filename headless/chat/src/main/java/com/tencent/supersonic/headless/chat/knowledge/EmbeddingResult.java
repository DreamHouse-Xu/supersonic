package com.tencent.supersonic.headless.chat.knowledge;

import com.google.common.base.Objects;
import com.tencent.supersonic.common.pojo.Constants;
import lombok.Data;
import lombok.ToString;

import java.util.Map;

@Data
@ToString
public class EmbeddingResult extends MapResult {
    // 就是queryId TextSegmentConvert.getQueryId(embedded)
    // 见:EmbeddingServiceImpl.convertToRetrieval
    // 指标|维度|数据集..id + 类型
    // 来自:Retrieval.id
    private String id;
    private Map<String, String> metadata;
    private boolean llmMatched;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        EmbeddingResult that = (EmbeddingResult) o;
        return Objects.equal(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String getMapKey() {
        return this.getName() + Constants.UNDERLINE + this.getId();
    }
}
