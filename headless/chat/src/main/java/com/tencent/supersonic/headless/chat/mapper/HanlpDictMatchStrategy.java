package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.HanlpMapResult;
import com.tencent.supersonic.headless.chat.knowledge.KnowledgeBaseService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.tencent.supersonic.headless.chat.mapper.MapperConfig.MAPPER_DETECTION_MAX_SIZE;
import static com.tencent.supersonic.headless.chat.mapper.MapperConfig.MAPPER_DETECTION_SIZE;
import static com.tencent.supersonic.headless.chat.mapper.MapperConfig.MAPPER_DIMENSION_VALUE_SIZE;

/**
 * HanlpDictMatchStrategy uses <a href="https://www.hanlp.com/">HanLP</a> to match schema elements.
 * It currently supports prefix and suffix matching against names, values and aliases.
 */
@Service
@Slf4j
public class HanlpDictMatchStrategy extends SingleMatchStrategy<HanlpMapResult> {

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    public List<HanlpMapResult> detectByStep(ChatQueryContext chatQueryContext, Set<Long> detectDataSetIds,
                                             String detectSegment, int offset) {
        // step1. pre search
        // 一次探测前后缀匹配结果返回个数 默认:20
        Integer oneDetectionMaxSize = Integer.valueOf(mapperConfig.getParameterValue(MAPPER_DETECTION_MAX_SIZE));
        LinkedHashSet<HanlpMapResult> hanlpMapResults = knowledgeBaseService
                .prefixSearch(detectSegment, oneDetectionMaxSize,chatQueryContext.getModelIdToDataSetIds(), detectDataSetIds)
                .stream().collect(Collectors.toCollection(LinkedHashSet::new));
        // step2. suffix search
        LinkedHashSet<HanlpMapResult> suffixHanlpMapResults = knowledgeBaseService
                .suffixSearch(detectSegment, oneDetectionMaxSize,chatQueryContext.getModelIdToDataSetIds(), detectDataSetIds)
                .stream().collect(Collectors.toCollection(LinkedHashSet::new));

        hanlpMapResults.addAll(suffixHanlpMapResults);

        if (CollectionUtils.isEmpty(hanlpMapResults)) {
            return new ArrayList<>();
        }
        // step3. merge pre/suffix result
        hanlpMapResults = hanlpMapResults.stream()
                .sorted((a, b) -> -(b.getName().length() - a.getName().length()))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // step4. filter by similarity
        hanlpMapResults = hanlpMapResults.stream()
                // getThresholdMatch 根据词性 获取配置的threshold、minThreshold,
                //  然后再根据chatQueryContext.getRequest().getMapModeEnum() 通过公式计算出最低threshold
                .filter(term -> term.getSimilarity() >= getThresholdMatch(term.getNatures(),chatQueryContext))
                .filter(term -> CollectionUtils.isNotEmpty(term.getNatures()))
                .map(parseResult -> {
                    parseResult.setOffset(offset);
                    return parseResult;
                }).collect(Collectors.toCollection(LinkedHashSet::new));

        log.debug("detectSegment:{},after isSimilarity parseResults:{}", detectSegment,
                hanlpMapResults);

        // step5. take only M dimensionValue or N-M metric/dimension value per rond.
        // 一次探测返回维度值结果个数 默认:1
        int oneDetectionValueSize = Integer.valueOf(mapperConfig.getParameterValue(MAPPER_DIMENSION_VALUE_SIZE));
        // 查找存在 _{modelId}_{dimensionId} 维度值类型的匹配结果
        List<HanlpMapResult> dimensionValues = hanlpMapResults.stream()
                .filter(entry -> mapperHelper.existDimensionValues(entry.getNatures()))
                .limit(oneDetectionValueSize).collect(Collectors.toList());
        // 在每次探测后, 将前后缀匹配的结果合并, 并根据相似度阈值过滤后的结果个数 默认:8
        Integer oneDetectionSize = Integer.valueOf(mapperConfig.getParameterValue(MAPPER_DETECTION_SIZE));

        List<HanlpMapResult> oneRoundResults = new ArrayList<>();
        // add the dimensionValue if it exists
        if (CollectionUtils.isNotEmpty(dimensionValues)) {
            oneRoundResults.addAll(dimensionValues);
        }
        // fill the rest of the list with other results, excluding the dimensionValue if it was
        // added
        if (oneRoundResults.size() < oneDetectionSize) {
            List<HanlpMapResult> additionalResults = hanlpMapResults.stream()
                    .filter(entry -> !mapperHelper.existDimensionValues(entry.getNatures())
                            && !oneRoundResults.contains(entry))
                    .limit(oneDetectionSize - oneRoundResults.size()).collect(Collectors.toList());
            oneRoundResults.addAll(additionalResults);
        }
        return oneRoundResults;
    }

    public double getThresholdMatch(List<String> natures, ChatQueryContext chatQueryContext) {
        Double threshold = Double.valueOf(mapperConfig.getParameterValue(MapperConfig.MAPPER_NAME_THRESHOLD));
        Double minThreshold = Double .valueOf(mapperConfig.getParameterValue(MapperConfig.MAPPER_NAME_THRESHOLD_MIN));
        //如果是维度值类型词性
        if (mapperHelper.existDimensionValues(natures)) {
            threshold = Double
                    .valueOf(mapperConfig.getParameterValue(MapperConfig.MAPPER_VALUE_THRESHOLD));
            minThreshold = Double.valueOf(
                    mapperConfig.getParameterValue(MapperConfig.MAPPER_VALUE_THRESHOLD_MIN));
        }

        return getThreshold(threshold, minThreshold, chatQueryContext.getRequest().getMapModeEnum());
    }
}
