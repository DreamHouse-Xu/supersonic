package com.tencent.supersonic.headless.chat.parser.rule;

import com.google.common.collect.Lists;
import com.tencent.supersonic.headless.api.pojo.SchemaElementMatch;
import com.tencent.supersonic.headless.api.pojo.SchemaMapInfo;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.parser.SemanticParser;
import com.tencent.supersonic.headless.chat.query.SemanticQuery;
import com.tencent.supersonic.headless.chat.query.rule.RuleSemanticQuery;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.List;

/**
 * RuleSqlParser resolves a specific SemanticQuery according to co-appearance of certain schema
 * element types.
 */
@Slf4j
public class RuleSqlParser implements SemanticParser {

    private static final List<SemanticParser> auxiliaryParsers =
            Arrays.asList(new TimeRangeParser(), new AggregateTypeParser());

    /**
     * 见ChatWorkflowEngine.performParsing 语义解析
     * @param chatQueryContext
     */
    @Override
    public void parse(ChatQueryContext chatQueryContext) {
        if (!chatQueryContext.getCandidateQueries().isEmpty()) {
            return;//说明已经被其他解析器处理过,确保解析器按照预期顺序执行,如果前面的解析器已经生成了候选查询，当前解析器就不需要再处理
        }
        SchemaMapInfo mapInfo = chatQueryContext.getMapInfo();
        List<SemanticQuery> candidateQueries = Lists.newArrayList();
        // iterate all schemaElementMatches to resolve query mode
        for (Long dataSetId : mapInfo.getMatchedDataSetInfos()) {
            // 获取所有数据集id对应的schema match列表
            List<SchemaElementMatch> elementMatches = mapInfo.getMatchedElements(dataSetId);
            //通过schema match列表把能匹配上的语义规则查询对象(构建好SemanticParseInfo)的返回
            List<RuleSemanticQuery> queries =
                    RuleSemanticQuery.resolve(dataSetId, elementMatches, chatQueryContext);
            candidateQueries.addAll(queries);
        }
        chatQueryContext.setCandidateQueries(candidateQueries);
        // 这里会触发chatQueryContext.getCandidateQueries() 导致获取得分最高的重新设置chatQueryContext.setCandidateQueries
        //new TimeRangeParser(), 语义解析 时间范围, 比如: 2020-01-01 ~ 2020-01-02,最近等,更新dateConf(只对分区时间维度有效)
        //new AggregateTypeParser() 一个用于从用户查询中提取聚合类型信息的语义解析器类,更新AggregateTypeEnum aggType
        auxiliaryParsers.forEach(p -> p.parse(chatQueryContext));

        candidateQueries.forEach(query -> query.buildS2Sql(
                chatQueryContext.getDataSetSchema(query.getParseInfo().getDataSetId())));
    }
}
