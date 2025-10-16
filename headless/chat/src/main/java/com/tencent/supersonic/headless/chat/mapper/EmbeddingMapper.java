package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.common.pojo.enums.Text2SQLType;
import com.tencent.supersonic.common.util.ContextUtils;
import com.tencent.supersonic.common.util.JsonUtil;
import com.tencent.supersonic.headless.api.pojo.SchemaElement;
import com.tencent.supersonic.headless.api.pojo.SchemaElementMatch;
import com.tencent.supersonic.headless.api.pojo.SchemaElementType;
import com.tencent.supersonic.headless.api.pojo.SchemaMapInfo;
import com.tencent.supersonic.headless.api.pojo.enums.MapModeEnum;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.EmbeddingResult;
import com.tencent.supersonic.headless.chat.knowledge.builder.BaseWordBuilder;
import com.tencent.supersonic.headless.chat.knowledge.helper.HanlpHelper;
import dev.langchain4j.store.embedding.Retrieval;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;

/**
 * A mapper that recognizes schema elements with vector embedding.
 */
@Slf4j
public class EmbeddingMapper extends BaseMapper {

    @Override
    public boolean accept(ChatQueryContext chatQueryContext) {
        boolean b0 = MapModeEnum.LOOSE.equals(chatQueryContext.getRequest().getMapModeEnum());
        boolean b1 = chatQueryContext.getRequest().getText2SQLType() == Text2SQLType.LLM_OR_RULE;
        return b0 || b1;
    }

    public void doMap(ChatQueryContext chatQueryContext) {

        // TODO: 如果是在LOOSE执行过了，那么在LLM_OR_RULE阶段可以不用执行，所以这里缺乏一个状态来传递，暂时先忽略这个浪费行为吧
        SchemaMapInfo mappedInfo = chatQueryContext.getMapInfo();

        // 1. Query from embedding by queryText
        //  1.1 指定步长+长度,切割queryText ,然后向量检索(中间只保留相似度>0.9 && 检索的文本包含匹配的文本)
        //  1.2 如果配置了大模型开关,则再次通过自定义词典对queryText分词,然后向量检索,
        //      最后交给大模型增强过滤(EmbeddingResult.llmMatched=true)
        EmbeddingMatchStrategy matchStrategy = ContextUtils.getBean(EmbeddingMatchStrategy.class);
        List<EmbeddingResult> matchResults = getMatches(chatQueryContext, matchStrategy);

        // Process match results
        // MapResult.name存在小写字母 && 自定义词典中包含该词name,通过词典获取原始的name追加到matchResults中
        HanlpHelper.transLetterOriginal(matchResults);

        // 2. Build SchemaElementMatch based on match results
        for (EmbeddingResult matchResult : matchResults) {
            // 指标、维度id
            Long elementId = Retrieval.getLongId(matchResult.getId());
            // 数据集id
            Long dataSetId = Retrieval.getLongId(matchResult.getMetadata().get("dataSetId"));

            // Skip if dataSetId is null
            if (Objects.isNull(dataSetId)) {
                continue;
            }
            // SchemaElementType:DATASET, MODEL, METRIC, DIMENSION, VALUE, ID, DATE, TAG, TERM
            SchemaElementType elementType = SchemaElementType.valueOf(matchResult.getMetadata().get("type"));
            SchemaElement schemaElement = getSchemaElement(dataSetId, elementType, elementId,chatQueryContext.getSemanticSchema());

            // Skip if schemaElement is null
            if (schemaElement == null) {
                continue;
            }


            // Build SchemaElementMatch object
            SchemaElementMatch schemaElementMatch = SchemaElementMatch.builder()
                    .element(schemaElement)
                    .frequency(BaseWordBuilder.DEFAULT_FREQUENCY)//100000L
                    .word(matchResult.getName())//这个是匹配的文本(输出)
                    .similarity(matchResult.getSimilarity())
                    .detectWord(matchResult.getDetectWord()) // 这个是检索的文本(输入)
                    .build();
            schemaElementMatch.setLlmMatched(matchResult.isLlmMatched());

            // 3. Add SchemaElementMatch to mapInfo
            addToSchemaMap(chatQueryContext.getMapInfo(), dataSetId, schemaElementMatch);
        }
        if (CollectionUtils.isEmpty(matchResults)) {
            log.info("embedding mapper no match");
        } else {
            for (EmbeddingResult matchResult : matchResults) {
                log.info("embedding match name=[{}],detectWord=[{}],similarity=[{}],metadata=[{}]",
                        matchResult.getName(), matchResult.getDetectWord(),
                        matchResult.getSimilarity(), JsonUtil.toString(matchResult.getMetadata()));
            }
        }
    }

}
