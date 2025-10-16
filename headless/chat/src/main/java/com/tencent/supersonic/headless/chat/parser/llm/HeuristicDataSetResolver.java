package com.tencent.supersonic.headless.chat.parser.llm;

import com.tencent.supersonic.headless.api.pojo.SchemaElementMatch;
import com.tencent.supersonic.headless.api.pojo.SchemaElementType;
import com.tencent.supersonic.headless.api.pojo.SchemaMapInfo;
import com.tencent.supersonic.headless.api.pojo.SemanticParseInfo;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.CollectionUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;

/**
 *
 * 根据 [HeuristicDataSetResolver](file:///Users/xujiale/iwhaleProject/edu/supersonic/headless/chat/src/main/java/com/tencent/supersonic/headless/chat/parser/llm/HeuristicDataSetResolver.java#L23-L97) 类的实现，回答为什么只获取一个数据集 ID 的原因：
 *
 * ## 核心逻辑
 *
 * 1. **启发式选择策略**
 *    - 该类实现了启发式数据集选择算法，从多个匹配的数据集中选择**最合适的一个**
 *    - 选择依据是相似度比较规则，按优先级排序：
 *      1. 数据集匹配的最大相似度 ([maxDatesetSimilarity](file:///Users/xujiale/iwhaleProject/edu/supersonic/headless/api/src/main/java/com/tencent/supersonic/headless/api/pojo/SemanticParseInfo.java#L57-L57))
 *      2. 指标匹配的最大相似度 ([maxMetricSimilarity](file:///Users/xujiale/iwhaleProject/edu/supersonic/headless/api/src/main/java/com/tencent/supersonic/headless/api/pojo/SemanticParseInfo.java#L56-L56))
 *      3. 所有匹配元素的总相似度 ([totalSimilarity](file:///Users/xujiale/iwhaleProject/edu/supersonic/headless/api/src/main/java/com/tencent/supersonic/headless/api/pojo/SemanticParseInfo.java#L58-L58))
 *
 * 2. **选择过程**
 *    - 首先获取所有匹配的数据集 `matchedDataSets`
 *    - 如果候选数据集与用户指定的数据集有交集，则只保留交集部分
 *    - 如果只剩一个数据集，直接返回
 *    - 如果有多个数据集，通过 `selectDataSetByMatchSimilarity` 方法按相似度排序并选择最优的一个
 *
 * 3. **设计原因**
 *    - **查询精确性**：一次自然语言查询通常只针对一个明确的数据集，避免歧义
 *    - **处理效率**：只处理一个数据集比同时处理多个数据集更高效
 *    - **用户体验**：返回最相关的结果，而不是让用户在多个可能的结果中选择
 *
 * 因此，`HeuristicDataSetResolver.resolve` 方法的目的是从多个候选数据集中通过启发式规则选出最优的一个，而不是返回所有匹配的数据集。
 * HeuristicDataSetResolver select ONE most suitable data set out of matched data sets. The
 * selection is based on similarity comparison rule and the priority is like: 1.
 * maxSimilarity(matched dataset) 2. maxSimilarity(all matched metrics) 3. totalSimilarity(all
 * matched elements)
 */
@Slf4j
public class HeuristicDataSetResolver implements DataSetResolver {

    public Long resolve(ChatQueryContext chatQueryContext, Set<Long> agentDataSetIds) {
        SchemaMapInfo mapInfo = chatQueryContext.getMapInfo();
        Set<Long> matchedDataSets = mapInfo.getMatchedDataSetInfos();
        if (CollectionUtils.isNotEmpty(agentDataSetIds)) {
            matchedDataSets.retainAll(agentDataSetIds);//交集
        }
        if (matchedDataSets.size() == 1) {
            return matchedDataSets.stream().findFirst().get();
        }
        return selectDataSetByMatchSimilarity(mapInfo);
    }

    protected Long selectDataSetByMatchSimilarity(SchemaMapInfo schemaMap) {
        Map<Long, SemanticParseInfo.DataSetMatchResult> dataSetMatchRet =
                getDataSetMatchResult(schemaMap);
        Entry<Long, SemanticParseInfo.DataSetMatchResult> selectedDataset =
                dataSetMatchRet.entrySet().stream().sorted((o1, o2) -> {
                    double difference = o1.getValue().getMaxDatesetSimilarity()
                            - o2.getValue().getMaxDatesetSimilarity();
                    if (difference == 0) {
                        difference = o1.getValue().getMaxMetricSimilarity()
                                - o2.getValue().getMaxMetricSimilarity();
                        if (difference == 0) {
                            difference = o1.getValue().getTotalSimilarity()
                                    - o2.getValue().getTotalSimilarity();
                        }
                        if (difference == 0) {
                            difference = o1.getValue().getMaxMetricUseCnt()
                                    - o2.getValue().getMaxMetricUseCnt();
                        }
                    }
                    return difference >= 0 ? -1 : 1;
                }).findFirst().orElse(null);
        if (selectedDataset != null) {
            log.info("selectDataSet with multiple DataSets [{}]", selectedDataset.getKey());
            return selectedDataset.getKey();
        }

        return null;
    }

    protected Map<Long, SemanticParseInfo.DataSetMatchResult> getDataSetMatchResult(
            SchemaMapInfo schemaMap) {
        Map<Long, SemanticParseInfo.DataSetMatchResult> dateSetMatchRet = new HashMap<>();
        for (Entry<Long, List<SchemaElementMatch>> entry : schemaMap.getDataSetElementMatches()
                .entrySet()) {
            double maxMetricSimilarity = 0;
            double maxDatasetSimilarity = 0;
            double totalSimilarity = 0;
            long maxMetricUseCnt = 0L;
            for (SchemaElementMatch match : entry.getValue()) {
                if (SchemaElementType.DATASET.equals(match.getElement().getType())) {
                    maxDatasetSimilarity = Math.max(maxDatasetSimilarity, match.getSimilarity());
                }
                if (SchemaElementType.METRIC.equals(match.getElement().getType())) {
                    maxMetricSimilarity = Math.max(maxMetricSimilarity, match.getSimilarity());
                    if (Objects.nonNull(match.getElement().getUseCnt())) {
                        maxMetricUseCnt = Math.max(maxMetricUseCnt, match.getElement().getUseCnt());
                    }
                }
                totalSimilarity += match.getSimilarity();
            }
            dateSetMatchRet.put(entry.getKey(),
                    SemanticParseInfo.DataSetMatchResult.builder()
                            .maxMetricSimilarity(maxMetricSimilarity)
                            .maxDatesetSimilarity(maxDatasetSimilarity)
                            .totalSimilarity(totalSimilarity).build());
        }

        return dateSetMatchRet;
    }
}
