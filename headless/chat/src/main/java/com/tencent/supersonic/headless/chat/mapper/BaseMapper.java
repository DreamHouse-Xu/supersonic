package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.headless.api.pojo.DataSetSchema;
import com.tencent.supersonic.headless.api.pojo.SchemaElement;
import com.tencent.supersonic.headless.api.pojo.SchemaElementMatch;
import com.tencent.supersonic.headless.api.pojo.SchemaElementType;
import com.tencent.supersonic.headless.api.pojo.SchemaMapInfo;
import com.tencent.supersonic.headless.api.pojo.SemanticSchema;
import com.tencent.supersonic.headless.api.pojo.response.S2Term;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.helper.HanlpHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Slf4j
public abstract class BaseMapper implements SchemaMapper {

    /**
     * com.tencent.supersonic.headless.chat.mapper.SchemaMapper=\
     *     com.tencent.supersonic.headless.chat.mapper.EmbeddingMapper, \
     *         boolean b0 = MapModeEnum.LOOSE.equals(chatQueryContext.getRequest().getMapModeEnum());
     *         || boolean b1 = chatQueryContext.getRequest().getText2SQLType() == Text2SQLType.LLM_OR_RULE;
     *     com.tencent.supersonic.headless.chat.mapper.KeywordMapper, \
     *         永远执行 自定义词典前后缀匹配 & 数据库like匹配
     *     com.tencent.supersonic.headless.chat.mapper.QueryFilterMapper, \
     *          !chatQueryContext.getRequest().getDataSetIds().isEmpty()
     *          针对SchemaMapInfo mapInfo中对应数据集合
     *          追加chatQueryContext.request.queryFilters(QueryFilters) 构建的过滤项,作为过滤条件
     *     com.tencent.supersonic.headless.chat.mapper.PartitionTimeMapper,\
     *         只要不是Text2SQLType.ONLY_RULE & mapInfo不等于空
     *         针对 数据集中所有分区时间维度字段,添加到对应的mapInfo数据集中
     *     com.tencent.supersonic.headless.chat.mapper.TermDescMapper,\
     *         只要chatQueryContext.getMapInfo().getTermDescriptionToMap() 不等于空集合 & chatQueryContext.getRequest().isDescriptionMapped()==true
     *         遍历 chatQueryContext.getMapInfo().getTermDescriptionToMap() 获取term schema的描述,再次进行所有的SchemaMapper.map
     *     com.tencent.supersonic.headless.chat.mapper.AllFieldMapper
     *         只要MapModeEnum.ALL.equals(chatQueryContext.getRequest().getMapModeEnum())
     *         则把数据集下的所有指标、维度作为匹配的shema项替换之前匹配好的
     * @param chatQueryContext
     */
    @Override
    public void map(ChatQueryContext chatQueryContext) {
        if (!accept(chatQueryContext)) {
            return;
        }

        String simpleName = this.getClass().getSimpleName();
        long startTime = System.currentTimeMillis();
        log.debug("before {},mapInfo:{}", simpleName,
                chatQueryContext.getMapInfo().getDataSetElementMatches());

        try {
            doMap(chatQueryContext);
            MapFilter.filter(chatQueryContext);
        } catch (Exception e) {
            log.error("work error", e);
        }

        long cost = System.currentTimeMillis() - startTime;
        log.debug("after {},cost:{},mapInfo:{}", simpleName, cost,
                chatQueryContext.getMapInfo().getDataSetElementMatches());
    }

    public abstract void doMap(ChatQueryContext chatQueryContext);

    protected boolean accept(ChatQueryContext chatQueryContext) {
        return true;
    }

    public void addToSchemaMap(SchemaMapInfo schemaMap, Long dataSetId,SchemaElementMatch newElementMatch) {
        Map<Long, List<SchemaElementMatch>> dataSetElementMatches = schemaMap.getDataSetElementMatches();
        List<SchemaElementMatch> schemaElementMatches =
                dataSetElementMatches.computeIfAbsent(dataSetId, k -> new ArrayList<>());

        AtomicBoolean shouldAddNew = new AtomicBoolean(true);

        schemaElementMatches.removeIf(existingElementMatch -> {
            if (isEquals(existingElementMatch, newElementMatch)) {
                if (newElementMatch.getSimilarity() > existingElementMatch.getSimilarity()) {
                    return true;
                } else {
                    shouldAddNew.set(false);
                }
            }
            return false;
        });

        if (shouldAddNew.get()) {
            schemaElementMatches.add(newElementMatch);
        }
    }

    private static boolean isEquals(SchemaElementMatch existElementMatch,
            SchemaElementMatch newElementMatch) {
        SchemaElement existElement = existElementMatch.getElement();
        SchemaElement newElement = newElementMatch.getElement();
        if (!existElement.equals(newElement)) {
            return false;
        }
        if (SchemaElementType.VALUE.equals(newElement.getType())) {
            return existElementMatch.getWord().equalsIgnoreCase(newElementMatch.getWord());
        }
        return true;
    }

    public SchemaElement getSchemaElement(Long dataSetId, SchemaElementType elementType,
            Long elementID, SemanticSchema semanticSchema) {
        SchemaElement element = new SchemaElement();
        DataSetSchema dataSetSchema = semanticSchema.getDataSetSchemaMap().get(dataSetId);
        if (Objects.isNull(dataSetSchema)) {
            return null;
        }
        SchemaElement elementDb = dataSetSchema.getElement(elementType, elementID);
        if (Objects.isNull(elementDb)) {
            return null;
        }
        BeanUtils.copyProperties(elementDb, element);
        element.setAlias(getAlias(elementDb));
        return element;
    }

    public List<String> getAlias(SchemaElement element) {
        if (!SchemaElementType.VALUE.equals(element.getType())) {
            return element.getAlias();
        }
        if (org.apache.commons.collections.CollectionUtils.isNotEmpty(element.getAlias())
                && StringUtils.isNotEmpty(element.getName())) {
            return element.getAlias().stream()
                    .filter(aliasItem -> aliasItem.contains(element.getName()))
                    .collect(Collectors.toList());
        }
        return element.getAlias();
    }

    /**
     * EmbeddingMapper step into from doMap function
     * 
     * @param chatQueryContext
     * @param matchStrategy
     * @return
     * @param <T>
     */
    public <T> List<T> getMatches(ChatQueryContext chatQueryContext, MatchStrategy matchStrategy) {
        String queryText = chatQueryContext.getRequest().getQueryText();
        // 对输入字符串进行分词,然后针对分词结果的词性中数据模型id转换为数据集id,转换成s2term类对象集合返回
        List<S2Term> terms =
                HanlpHelper.getTerms(queryText, chatQueryContext.getModelIdToDataSetIds());
        // 过滤出 只保留指定datasetid集合的分词汇集合
        terms = HanlpHelper.getTerms(terms, chatQueryContext.getRequest().getDataSetIds());

        Map<MatchText, List<T>> matchResult = matchStrategy.match(chatQueryContext, terms,
                chatQueryContext.getRequest().getDataSetIds());
        List<T> matches = new ArrayList<>();
        if (Objects.isNull(matchResult)) {
            return matches;
        }
        // 获取matchResult 中第一个不为空的value List
        Optional<List<T>> first = matchResult.entrySet().stream()
                .filter(entry -> CollectionUtils.isNotEmpty(entry.getValue()))
                .map(entry -> entry.getValue()).findFirst();

        if (first.isPresent()) {
            matches = first.get();
        }
        return matches;
    }
}
