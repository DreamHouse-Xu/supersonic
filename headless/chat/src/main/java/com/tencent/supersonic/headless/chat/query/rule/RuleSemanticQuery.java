package com.tencent.supersonic.headless.chat.query.rule;

import com.tencent.supersonic.common.pojo.Aggregator;
import com.tencent.supersonic.common.pojo.Filter;
import com.tencent.supersonic.common.pojo.Order;
import com.tencent.supersonic.common.pojo.enums.FilterOperatorEnum;
import com.tencent.supersonic.headless.api.pojo.*;
import com.tencent.supersonic.headless.api.pojo.request.*;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.query.BaseSemanticQuery;
import com.tencent.supersonic.headless.chat.query.QueryManager;
import com.tencent.supersonic.headless.chat.utils.QueryReqBuilder;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.Map.Entry;
import java.util.stream.Collectors;

import static com.tencent.supersonic.headless.api.pojo.SchemaElementType.TERM;
import static com.tencent.supersonic.headless.chat.query.rule.QueryMatchOption.OptionType.OPTIONAL;
import static com.tencent.supersonic.headless.chat.query.rule.QueryMatchOption.RequireNumberType.AT_LEAST;

@Slf4j
@ToString
public abstract class RuleSemanticQuery extends BaseSemanticQuery {

    protected QueryMatcher queryMatcher = new QueryMatcher();

    public RuleSemanticQuery() {
        QueryManager.register(this);
        queryMatcher.addOption(TERM, OPTIONAL, AT_LEAST, 0);
    }

    public List<SchemaElementMatch> match(List<SchemaElementMatch> candidateElementMatches,
            ChatQueryContext queryCtx) {
        return queryMatcher.match(candidateElementMatches);
    }

    @Override
    public void buildS2Sql(DataSetSchema dataSetSchema) {
        QueryStructReq queryStructReq = convertQueryStruct();
        convertBizNameToName(dataSetSchema, queryStructReq);//这里把bizName转换成name
        QuerySqlReq querySQLReq = queryStructReq.convert();
        parseInfo.getSqlInfo().setParsedS2SQL(querySQLReq.getSql());
        parseInfo.getSqlInfo().setCorrectedS2SQL(querySQLReq.getSql());
    }

    protected QueryStructReq convertQueryStruct() {
        return QueryReqBuilder.buildStructReq(parseInfo);
    }

    protected void fillParseInfo(ChatQueryContext chatQueryContext, Long dataSetId) {
        SemanticSchema semanticSchema = chatQueryContext.getSemanticSchema();

        parseInfo.setQueryMode(getQueryMode());
        parseInfo.setDataSet(semanticSchema.getDataSet(dataSetId));
        parseInfo.setQueryConfig(semanticSchema.getQueryConfig(dataSetId));
        fillSchemaElement(parseInfo, semanticSchema);  //* 添加通过匹配的维度/指标 * 添加维度过滤
        fillScore(parseInfo);
        fillDateConfByInherited(parseInfo, chatQueryContext);
    }

    /**
     * 是否存在分区时间维度 则需要时间配置
     * @param chatQueryContext
     * @return
     */
    public boolean needFillDateConf(ChatQueryContext chatQueryContext) {
        Long dataSetId = parseInfo.getDataSetId();
        if (Objects.isNull(dataSetId) || dataSetId <= 0L) {
            return false;
        }
        return chatQueryContext.containsPartitionDimensions(dataSetId);
    }

    private void fillDateConfByInherited(SemanticParseInfo queryParseInfo,
            ChatQueryContext chatQueryContext) {
        SemanticParseInfo contextParseInfo = chatQueryContext.getRequest().getContextParseInfo();
        if (queryParseInfo.getDateInfo() != null || Objects.isNull(contextParseInfo)//如果当前查询已有日期信息 (queryParseInfo.getDateInfo() != null)，则不继承||如果上下文信息为空 (contextParseInfo 为 null)，则无法继承
                || Objects.isNull(contextParseInfo.getDateInfo())//如果上下文日期信息为空 (contextParseInfo.getDateInfo() 为 null)，则无法继承
                || needFillDateConf(chatQueryContext)) {//如果需要填充日期配置 (needFillDateConf 返回 true)，则不继承
            return;
        }

        if ((QueryManager.isDetailQuery(queryParseInfo.getQueryMode())
                && QueryManager.isDetailQuery(contextParseInfo.getQueryMode()))//DetailSemanticQuery 当当前查询和上下文查询都属于同一类型时才继承
                || (QueryManager.isMetricQuery(queryParseInfo.getQueryMode())//MetricSemanticQuery
                        && QueryManager.isMetricQuery(contextParseInfo.getQueryMode()))) {
            // inherit date info from context
            queryParseInfo.setDateInfo(contextParseInfo.getDateInfo());
            queryParseInfo.getDateInfo().setInherited(true);
        }
    }
    //该方法通过计算匹配元素的相似度和检测词长度来为查询结果打分，评分越高表示匹配质量越好
    private void fillScore(SemanticParseInfo parseInfo) {
        double totalScore = 0;
        //找出每种元素类型的最大相似度 schme match
        Map<SchemaElementType, SchemaElementMatch> maxSimilarityMatch = new HashMap<>();
        for (SchemaElementMatch match : parseInfo.getElementMatches()) {
            SchemaElementType type = match.getElement().getType();
            if (!maxSimilarityMatch.containsKey(type)
                    || match.getSimilarity() > maxSimilarityMatch.get(type).getSimilarity()) {
                maxSimilarityMatch.put(type, match);
            }
        }

        for (SchemaElementMatch match : maxSimilarityMatch.values()) {
            totalScore += match.getDetectWord().length() * match.getSimilarity();
        }

        parseInfo.setScore(parseInfo.getScore() + totalScore);
    }

    /**
     * 添加通过匹配的维度/指标
     * 添加维度过滤
     * @param parseInfo
     * @param semanticSchema
     */
    private void fillSchemaElement(SemanticParseInfo parseInfo, SemanticSchema semanticSchema) {
        // 维度id 与 维度值 schme match 列表映射关系
        Map<Long, List<SchemaElementMatch>> dim2Values = new HashMap<>();

        for (SchemaElementMatch schemaMatch : parseInfo.getElementMatches()) {
            SchemaElement element = schemaMatch.getElement();
            element.setOrder(1 - schemaMatch.getSimilarity());// 这里代表order越小,越排前(相似度越大,越靠前)
            switch (element.getType()) {
                case VALUE:
                    SchemaElement dimElement =
                            semanticSchema.getElement(SchemaElementType.DIMENSION, element.getId());
                    if (dimElement != null) {
                        if (dim2Values.containsKey(element.getId())) {
                            dim2Values.get(element.getId()).add(schemaMatch);
                        } else {
                            dim2Values.put(element.getId(),
                                    new ArrayList<>(Collections.singletonList(schemaMatch)));
                        }
                    }
                    break;
                case DIMENSION:
                    parseInfo.getDimensions().add(element);
                    break;
                case METRIC:
                    parseInfo.getMetrics().add(element);
                    break;
                default:
            }
        }
        addToFilters(dim2Values, parseInfo, semanticSchema, SchemaElementType.DIMENSION);
    }

    /**
     * 通过匹配的维度值--->添加维度过滤条件
     *
     * @param id2Values
     * @param parseInfo
     * @param semanticSchema
     * @param elementType
     */
    private void addToFilters(Map<Long, List<SchemaElementMatch>> id2Values,
            SemanticParseInfo parseInfo, SemanticSchema semanticSchema,
            SchemaElementType elementType) {
        if (id2Values == null || id2Values.isEmpty()) {
            return;
        }
        for (Entry<Long, List<SchemaElementMatch>> entry : id2Values.entrySet()) {
            SchemaElement dimension = semanticSchema.getElement(elementType, entry.getKey());
            if (dimension.isPartitionTime()) {
                continue;
            }
            if (entry.getValue().size() == 1) {
                SchemaElementMatch schemaMatch = entry.getValue().get(0);
                QueryFilter dimensionFilter = new QueryFilter();
                dimensionFilter.setValue(schemaMatch.getWord());
                dimensionFilter.setBizName(dimension.getBizName());
                dimensionFilter.setName(dimension.getName());
                dimensionFilter.setOperator(FilterOperatorEnum.EQUALS);
                dimensionFilter.setElementID(schemaMatch.getElement().getId());
                parseInfo.getDimensionFilters().add(dimensionFilter);
            } else {
                QueryFilter dimensionFilter = new QueryFilter();
                List<String> values = new ArrayList<>();
                entry.getValue().forEach(i -> values.add(i.getWord()));
                dimensionFilter.setValue(values);
                dimensionFilter.setBizName(dimension.getBizName());
                dimensionFilter.setName(dimension.getName());
                dimensionFilter.setOperator(FilterOperatorEnum.IN);
                dimensionFilter.setElementID(entry.getKey());
                parseInfo.getDimensionFilters().add(dimensionFilter);
            }
        }
    }

    protected boolean isMultiStructQuery() {
        return false;
    }

    public SemanticQueryReq multiStructExecute() {
        String queryMode = parseInfo.getQueryMode();

        if (parseInfo.getDataSetId() != null || StringUtils.isEmpty(queryMode)
                || !QueryManager.containsRuleQuery(queryMode)) {
            // reach here some error may happen
            log.error("not find QueryMode");
            throw new RuntimeException("not find QueryMode");
        }

        return convertQueryMultiStruct();
    }

    /**
     * 见RuleSqlParser.parse 规则语义解析
     * 当前的设计方案是，通过经验整理一份表单，如下表所示，明确列举每类语义对象（指标/维度/取值/时间/算子）的组合会映射到哪一种查询意图
     * Rule-based parser再根据schema mapping的结果，从表单(各个RuleSemanticQuery中规定的QueryMatcher)中查到对应的查询意图RuleSemanticQuery
     * @param dataSetId
     * @param candidateElementMatches
     * @param chatQueryContext
     * @return
     */
    public static List<RuleSemanticQuery> resolve(Long dataSetId,
            List<SchemaElementMatch> candidateElementMatches, // dataSetId对应的match schema项列表
                                                   ChatQueryContext chatQueryContext) {
        List<RuleSemanticQuery> matchedQueries = new ArrayList<>();

        /**
         * RuleSemanticQuery (com.tencent.supersonic.headless.chat.query.rule)
             * DetailSemanticQuery (com.tencent.supersonic.headless.chat.query.rule.detail)
                 * DetailValueQuery (com.tencent.supersonic.headless.chat.query.rule.detail)---order 1
         *               总结: 最少1个要求:VALUE;最多0个要求(不期望匹配到):METRIC、DIMENSION;过滤TAG、DATE、MODEL、ID;最少0个(可有可无):TERM、DATASET;
                         TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0), //在当前查询匹配中被忽略，不参与匹配判断
                         DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0), //在当前查询匹配中被忽略，不参与匹配判断
                         TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0), ////至少需要0个数据集元素（可选）
                         METRIC=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_MOST, requireNumber=0), //最多需要0个指标元素（这里设置为0意味着不期望匹配到指标）
                         DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0), //至少需要0个数据集元素（可选）
                         MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0), //在当前查询匹配中被忽略，不参与匹配判断
                         ID=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0), //在当前查询匹配中被忽略，不参与匹配判断
                         DIMENSION=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_MOST, requireNumber=0), //最多需要0个维度元素（这里设置为0意味着不期望匹配到维度）
                         VALUE=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1)}, //至少需要1个值元素，没有则不匹配
                         supportCompare=false, supportOrderBy=false, orderByTypes=[MAX, MIN, "
                 * DetailDimensionQuery (com.tencent.supersonic.headless.chat.query.rule.detail) order -4
         *              总结: 最少1个要求:DIMENSION;最多0个要求(不期望匹配到):无;过滤TAG、DATE、MODEL、METRIC;最少0个(可有可无):TERM、DATASET、ID、VLUE;
                         TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                         DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                         TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                         METRIC=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                         DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                         MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                         ID=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                         DIMENSION=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
                         VALUE=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0)},
                         supportCompare=false, supportOrderBy=false, orderByTypes=[MAX, MIN"
             * MetricSemanticQuery (com.tencent.supersonic.headless.chat.query.rule.metric)
                 * MetricTopNQuery (com.tencent.supersonic.headless.chat.query.rule.metric)。---order 2
         *             总结: 最少1个要求:METRIC,DIMENSION;最多0个要求(不期望匹配到):无;过滤TAG、DATE、MODEL、ID;最少0个(可有可无):TERM、DATASET、VALUE;
             *         TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
             *         DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
             *         TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
             *         METRIC=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
             *         DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
             *         MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
             *         ID=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
             *         DIMENSION=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
             *         VALUE=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0)},
             *     supportCompare=false, supportOrderBy=true, orderByTypes=[MAX, MIN,"
                 * MetricGroupByQuery (com.tencent.supersonic.headless.chat.query.rule.metric) ---order 3
         *             总结: 最少1个要求:METRIC,DIMENSION;最多0个要求(不期望匹配到):无;过滤TAG、DATE、MODEL、ID;最少0个(可有可无):TERM、DATASET、VALUE;
                     TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                     METRIC=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
                     DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                     MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     ID=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DIMENSION=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
                     VALUE=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0)},
                     supportCompare=false, supportOrderBy=false, orderByTypes=[MAX, MIN"
                 * MetricModelQuery (com.tencent.supersonic.headless.chat.query.rule.metric) --order --5
         *          总结: 最少1个要求:METRIC;最多1个要求:DATASET;过滤TAG、DATE、MODEL、ID、DIMENSION、VALUE;最少0个(可有可无):TERM;
                     TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                     METRIC=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
                     DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_MOST, requireNumber=1),
                     MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     ID=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DIMENSION=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     VALUE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0)},
                     supportCompare=false, supportOrderBy=false, orderByTypes=[MAX, MIN, TOPN]))"
                 * MetricFilterQuery (com.tencent.supersonic.headless.chat.query.rule.metric)--order --6
         *           总结: 最少1个要求:METRIC、VALUE;过滤TAG、DATE、MODEL、ID、DIMENSION;最少0个(可有可无):TERM、DATASET;
                     TAG=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DATE=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     TERM=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                     METRIC=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1),
                     DATASET=QueryMatchOption(schemaElementOption=OPTIONAL, requireNumberType=AT_LEAST, requireNumber=0),
                     MODEL=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     ID=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     DIMENSION=QueryMatchOption(schemaElementOption=UNUSED, requireNumberType=EQUAL, requireNumber=0),
                     VALUE=QueryMatchOption(schemaElementOption=REQUIRED, requireNumberType=AT_LEAST, requireNumber=1)},
                     supportCompare=false, supportOrderBy=false, orderByTypes=[MAX, MIN, TOP"
         */
        for (RuleSemanticQuery semanticQuery : QueryManager.getRuleQueries()) {
            //MetricTopNQuery 查询文本正则匹配(.*)(最大|最高|最多)(.*)后再super.match、
            //RuleSemanticQuery 通过QueryMatcher queryMatcher进行匹配,只要不匹配则返回空集合,否则过滤掉UNSED声明的元素
            List<SchemaElementMatch> matches =
                    semanticQuery.match(candidateElementMatches, chatQueryContext);
            if (!matches.isEmpty()) {
                RuleSemanticQuery query =
                        QueryManager.createRuleQuery(semanticQuery.getQueryMode());
                query.getParseInfo().getElementMatches().addAll(matches);
                // 这里是核心
                query.fillParseInfo(chatQueryContext, dataSetId);
                matchedQueries.add(query);
            }
        }
        return matchedQueries;
    }

    protected QueryMultiStructReq convertQueryMultiStruct() {
        return QueryReqBuilder.buildMultiStructReq(parseInfo);
    }


    protected void convertBizNameToName(DataSetSchema dataSetSchema,
            QueryStructReq queryStructReq) {
        Map<String, String> bizNameToName = dataSetSchema.getBizNameToName();
        List<Order> orders = queryStructReq.getOrders();
        if (CollectionUtils.isNotEmpty(orders)) {
            for (Order order : orders) {
                order.setColumn(bizNameToName.get(order.getColumn()));
            }
        }
        List<Aggregator> aggregators = queryStructReq.getAggregators();
        if (CollectionUtils.isNotEmpty(aggregators)) {
            for (Aggregator aggregator : aggregators) {
                aggregator.setColumn(bizNameToName.get(aggregator.getColumn()));
            }
        }
        List<String> groups = queryStructReq.getGroups();
        if (CollectionUtils.isNotEmpty(groups)) {
            groups = groups.stream().map(bizNameToName::get).collect(Collectors.toList());
            queryStructReq.setGroups(groups);
        }
        List<Filter> dimensionFilters = queryStructReq.getDimensionFilters();
        if (CollectionUtils.isNotEmpty(dimensionFilters)) {
            dimensionFilters
                    .forEach(filter -> filter.setName(bizNameToName.get(filter.getBizName())));
        }
        List<Filter> metricFilters = queryStructReq.getMetricFilters();
        if (CollectionUtils.isNotEmpty(metricFilters)) {
            metricFilters.forEach(filter -> filter.setName(bizNameToName.get(filter.getBizName())));
        }
    }

}
