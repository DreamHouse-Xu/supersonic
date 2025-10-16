package com.tencent.supersonic.headless.chat.query;

import com.tencent.supersonic.headless.chat.query.llm.LLMSemanticQuery;
import com.tencent.supersonic.headless.chat.query.llm.s2sql.LLMSqlQuery;
import com.tencent.supersonic.headless.chat.query.rule.RuleSemanticQuery;
import com.tencent.supersonic.headless.chat.query.rule.detail.DetailSemanticQuery;
import com.tencent.supersonic.headless.chat.query.rule.metric.MetricSemanticQuery;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class QueryManager {

    private final static Map<String, RuleSemanticQuery> ruleQueryMap = new ConcurrentHashMap<>();
    private final static Map<String, LLMSemanticQuery> llmQueryMap = new ConcurrentHashMap<>();

    /**
     * BaseSemanticQuery (com.tencent.supersonic.headless.chat.query)
         * RuleSemanticQuery (com.tencent.supersonic.headless.chat.query.rule)
         *      DetailSemanticQuery (com.tencent.supersonic.headless.chat.query.rule.detail)
         *          DetailDimensionQuery (com.tencent.supersonic.headless.chat.query.rule.detail)
         *          DetailValueQuery (com.tencent.supersonic.headless.chat.query.rule.detail)
         *      MetricSemanticQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
         *          MetricTopNQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
         *          MetricGroupByQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
         *          MetricModelQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
         *          MetricFilterQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
         * LLMSemanticQuery (com.tencent.supersonic.headless.chat.query.llm)
         *      LLMSqlQuery (com.tencent.supersonic.headless.chat.query.llm.s2sql) key:LLM_S2SQL
     * @param query
     */
    public static void register(SemanticQuery query) {
        if (query instanceof RuleSemanticQuery) {
            ruleQueryMap.put(query.getQueryMode(), (RuleSemanticQuery) query);
        } else if (query instanceof LLMSemanticQuery) {
            llmQueryMap.put(query.getQueryMode(), (LLMSemanticQuery) query);
        }
    }

    public static SemanticQuery createQuery(String queryMode) {
        if (containsRuleQuery(queryMode)) {
            return createRuleQuery(queryMode);
        }
        return createLLMQuery(queryMode);
    }

    public static RuleSemanticQuery createRuleQuery(String queryMode) {
        RuleSemanticQuery semanticQuery = ruleQueryMap.get(queryMode);
        return (RuleSemanticQuery) getSemanticQuery(queryMode, semanticQuery);
    }

    public static void main(String[] args) {
        // 模拟注册查询实例
        // 注意：这里需要具体的 SemanticQuery 实现类来进行测试
        // 假设我们有 TestRuleQuery 和 TestLLMQuery 两个实现类


        LLMSqlQuery llmQuery = new LLMSqlQuery();

        System.out.println("registe llmQuery: " + llmQuery);
        // 注册查询
        QueryManager.register(llmQuery);
        System.out.println(QueryManager.llmQueryMap);
        // 测试创建查询
        SemanticQuery createdRuleQuery = QueryManager.createQuery(LLMSqlQuery.QUERY_MODE);
        System.out.println("Created Rule Query: " + createdRuleQuery);

        System.out.println(QueryManager.llmQueryMap);


    }

    public static LLMSemanticQuery createLLMQuery(String queryMode) {
        LLMSemanticQuery semanticQuery = llmQueryMap.get(queryMode);
        return (LLMSemanticQuery) getSemanticQuery(queryMode, semanticQuery);
    }

    private static SemanticQuery getSemanticQuery(String queryMode, SemanticQuery semanticQuery) {
        if (Objects.isNull(semanticQuery)) {
            return null;
        }
        try {
            return semanticQuery.getClass().getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean containsRuleQuery(String queryMode) {
        if (queryMode == null) {
            return false;
        }
        return ruleQueryMap.containsKey(queryMode);
    }

    public static boolean isMetricQuery(String queryMode) {
        if (queryMode == null || !ruleQueryMap.containsKey(queryMode)) {
            return false;
        }
        return ruleQueryMap.get(queryMode) instanceof MetricSemanticQuery;
    }

    public static boolean isDetailQuery(String queryMode) {
        if (queryMode == null || !ruleQueryMap.containsKey(queryMode)) {
            return false;
        }
        return ruleQueryMap.get(queryMode) instanceof DetailSemanticQuery;
    }

    public static List<RuleSemanticQuery> getRuleQueries() {
        return new ArrayList<>(ruleQueryMap.values());
    }
}
