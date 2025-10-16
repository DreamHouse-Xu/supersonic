package com.tencent.supersonic.common.service.impl;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.tencent.supersonic.common.service.EmbeddingService;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.provider.ModelProvider;
import dev.langchain4j.store.embedding.BaseEmbeddingStoreFactory;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreFactoryProvider;
import dev.langchain4j.store.embedding.Retrieval;
import dev.langchain4j.store.embedding.RetrieveQuery;
import dev.langchain4j.store.embedding.RetrieveQueryResult;
import dev.langchain4j.store.embedding.TextSegmentConvert;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.MapUtils;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
public class EmbeddingServiceImpl implements EmbeddingService {

    private Cache<String, Boolean> cache = CacheBuilder.newBuilder().maximumSize(10000)
            .expireAfterWrite(10, TimeUnit.HOURS).build();

    /**
     * case1:MetaEmbeddingListener 触发调用 collectionName:meta_collection
     * 1、数据模型 TextSegment: text:模型名称,metadata:数据模型各个字段
     * 2、维度 TextSegment: text:维度名称,metadata:维度各个字段
     * 3、指标 TextSegment: text:指标名称,metadata:指标各个字段
     * case2 MetaEmbeddingTask 定时任务
     * 1、维度 TextSegment:text:维度名称,metadata:维度各个字段
     * 2、指标 TextSegment: text:指标名称,metadata:指标各个字段
     * case3 插件添加的时候,通过事件驱动调用
     * 1、插件问题文本 TextSegment: text: 插件问题文本
     * @param collectionName
     * @param queries
     */
    @Override
    public void addQuery(String collectionName, List<TextSegment> queries) {
        // 构建 嵌入存储 抽象工厂模式
        // step1: 通过嵌入存储工厂Provider 获取 嵌入存储的Factory(嵌入存储配置 <-> 嵌入存储工厂)
        // step2: 根据指定嵌入存储Factory 针对不同的colletion获取 指定的`嵌入存储`
        EmbeddingStore embeddingStore =
                EmbeddingStoreFactoryProvider.getFactory().create(collectionName);
        for (TextSegment query : queries) {
            String question = query.text();
            try {
                // 构建 嵌入模型 工厂模式
                // 这里通过spring bean 先在ModelProvider中注册Map<String, ModelFactory> factories
                EmbeddingModel embeddingModel = ModelProvider.getEmbeddingModel();
                // 嵌入模型 把 文本转换为潜入向量
                Embedding embedding = embeddingModel.embed(question).content();
                // 针对嵌入模型存储 过滤 元数据queryId相等的所有向量,对比向量相似度=1 判断是否存在
                boolean existSegment = existSegment(embeddingStore, query, embedding);
                if (existSegment) {
                    continue;
                }
                embeddingStore.add(embedding, query);
                cache.put(TextSegmentConvert.getQueryId(query), true);
            } catch (Exception e) {
                log.error("embeddingModel embed error question: {}, embeddingStore: {}", question,
                        embeddingStore.getClass().getSimpleName(), e);
            }
        }
    }

    private boolean existSegment(EmbeddingStore embeddingStore, TextSegment query,
            Embedding embedding) {
        String queryId = TextSegmentConvert.getQueryId(query);
        if (queryId == null) {
            return false;
        }
        // Check cache first
        Boolean cachedResult = cache.getIfPresent(queryId);
        if (cachedResult != null) {
            return cachedResult;
        }
        Map<String, Object> filterCondition = new HashMap<>();
        filterCondition.put(TextSegmentConvert.QUERY_ID, queryId);
        Filter filter = createCombinedFilter(filterCondition);
        EmbeddingSearchRequest request = EmbeddingSearchRequest.builder().queryEmbedding(embedding)// 设置要搜索的查询文本对应的嵌入向量,用于计算与存储中向量的相似度
                .filter(filter)// 设置元数据过滤条件,只在满足过滤条件的向量中进行相似度搜索
                .minScore(1.0d)// 设置最小相似度阈值为1.0;只返回相似度分数>=1.0的结果;这个值非常高，基本上要求完全匹配
                .maxResults(1)// 限制最多返回1个匹配结果
                .build();

        EmbeddingSearchResult result = embeddingStore.search(request);
        List<EmbeddingMatch<TextSegment>> relevant = result.matches();
        boolean exists = CollectionUtils.isNotEmpty(relevant);
        cache.put(queryId, exists);
        return exists;
    }

    @Override
    public void deleteQuery(String collectionName, List<TextSegment> queries) {
        EmbeddingStore embeddingStore =
                EmbeddingStoreFactoryProvider.getFactory().create(collectionName);
        try {

            List<String> queryIds =
                    queries.stream().map(textSegment -> TextSegmentConvert.getQueryId(textSegment))
                            .filter(Objects::nonNull).collect(Collectors.toList());
            if (CollectionUtils.isNotEmpty(queryIds)) {
                MetadataFilterBuilder filterBuilder =
                        new MetadataFilterBuilder(TextSegmentConvert.QUERY_ID);
                Filter filter = filterBuilder.isIn(queryIds);
                embeddingStore.removeAll(filter);
                queryIds.stream().forEach(queryId -> cache.put(queryId, false));
            }

        } catch (Exception e) {
            log.error("deleteQuery error,collectionName:{},queries:{}", collectionName, queries);
        }
    }

    /**
     * MetaEmbeddingService.retrieveQuery 调用(主要是对用户输入的字符串片段--遍历-->进行向量召回,)
     * 注意: 这里返回对象是多个,每个与RetrieveQuery.queryTextsList查询输入字符串列表一一对应
     *       num 是召回数量 RetrieveQueryResult.retrieval.size ==num
     * @param collectionName
     * @param retrieveQuery
     * @param num
     * @return
     */
    @Override
    public List<RetrieveQueryResult> retrieveQuery(String collectionName,
            RetrieveQuery retrieveQuery, int num) {
        EmbeddingStore embeddingStore =
                EmbeddingStoreFactoryProvider.getFactory().create(collectionName);
        EmbeddingModel embeddingModel = ModelProvider.getEmbeddingModel();
        Map<String, Object> filterCondition = retrieveQuery.getFilterCondition();
        // 对用户输入的字符串片段--遍历-->进行向量召回
        return retrieveQuery
                .getQueryTextsList().stream().map(queryText -> retrieveSingleQuery(queryText,
                        embeddingModel, embeddingStore, filterCondition, num))
                .collect(Collectors.toList());
    }

    @Override
    public void removeAll() {
        BaseEmbeddingStoreFactory factory =
                (BaseEmbeddingStoreFactory) EmbeddingStoreFactoryProvider.getFactory();
        Map<String, EmbeddingStore<TextSegment>> collectionNameToStore =
                factory.getCollectionNameToStore();
        for (EmbeddingStore<TextSegment> embeddingStore : collectionNameToStore.values()) {
            embeddingStore.removeAll();
        }
        cache.invalidateAll();
    }

    private RetrieveQueryResult retrieveSingleQuery(String queryText, EmbeddingModel embeddingModel,
            EmbeddingStore embeddingStore, Map<String, Object> filterCondition, int num) {
        Embedding embeddedText = embeddingModel.embed(queryText).content();
        // 使用and 逻辑组装过滤条件
        Filter filter = createCombinedFilter(filterCondition);
        // 构建向量检索请求对象
        EmbeddingSearchRequest request = EmbeddingSearchRequest.builder()
                .queryEmbedding(embeddedText).filter(filter).maxResults(num).build();
        // 执行向量检索
        EmbeddingSearchResult<TextSegment> result = embeddingStore.search(request);

        List<Retrieval> retrievals = result.matches().stream().map(this::convertToRetrieval)
                .sorted(Comparator.comparingDouble(Retrieval::getSimilarity)).limit(num)
                .collect(Collectors.toList());

        RetrieveQueryResult retrieveQueryResult = new RetrieveQueryResult();
        retrieveQueryResult.setQuery(queryText);
        retrieveQueryResult.setRetrieval(retrievals);
        return retrieveQueryResult;
    }

    /**
     * 将嵌入匹配结果转换为检索结果对象
     *
     * @param embeddingMatch 嵌入匹配结果，包含嵌入文本段和相似度分数
     * @return 转换后的检索结果对象
     */
    private Retrieval convertToRetrieval(EmbeddingMatch<TextSegment> embeddingMatch) {
        Retrieval retrieval = new Retrieval();
        TextSegment embedded = embeddingMatch.embedded();
        // 设置相似度分数
        retrieval.setSimilarity(embeddingMatch.score());
        // 从文本段元数据中提取查询ID
        retrieval.setId(TextSegmentConvert.getQueryId(embedded));
        // 设置查询文本内容
        retrieval.setQuery(embedded.text());
        // 复制文本段的元数据信息
        Map<String, Object> metadata = new HashMap<>();
        if (Objects.nonNull(embedded) && MapUtils.isNotEmpty(embedded.metadata().toMap())) {
            metadata.putAll(embedded.metadata().toMap());
        }
        retrieval.setMetadata(metadata);
        return retrieval;
    }

    public static Filter createCombinedFilter(Map<String, Object> criteriaMap) {
        if (MapUtils.isEmpty(criteriaMap)) {
            return null;
        }
        Filter combinedFilter = null;
        for (Map.Entry<String, Object> entry : criteriaMap.entrySet()) {
            String fieldName = entry.getKey();
            Object fieldValue = entry.getValue();
            Filter fieldFilter = null;
            if (fieldValue instanceof List) {
                // Create an OR filter for each value in the list
                for (String value : (List<String>) fieldValue) {
                    IsEqualTo equalToFilter = new IsEqualTo(fieldName, value);
                    fieldFilter = (fieldFilter == null) ? equalToFilter
                            : Filter.or(fieldFilter, equalToFilter);
                }
            } else if (fieldValue instanceof String) {
                // Create a simple equality filter
                fieldFilter = new IsEqualTo(fieldName, fieldValue);
            }
            // Combine the current field filter with the overall filter using AND logic
            if (fieldFilter != null) {
                combinedFilter = (combinedFilter == null) ? fieldFilter
                        : Filter.and(combinedFilter, fieldFilter);
            }
        }
        return combinedFilter;
    }
}
