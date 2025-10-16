package com.tencent.supersonic.headless.core.translator;

import com.tencent.supersonic.common.calcite.SqlMergeWithUtils;
import com.tencent.supersonic.common.pojo.enums.EngineType;
import com.tencent.supersonic.headless.api.pojo.response.QueryState;
import com.tencent.supersonic.headless.core.pojo.OntologyQuery;
import com.tencent.supersonic.headless.core.pojo.QueryStatement;
import com.tencent.supersonic.headless.core.pojo.SqlQuery;
import com.tencent.supersonic.headless.core.translator.optimizer.QueryOptimizer;
import com.tencent.supersonic.headless.core.translator.parser.QueryParser;
import com.tencent.supersonic.headless.core.utils.ComponentFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Component
@Slf4j
public class DefaultSemanticTranslator implements SemanticTranslator {

    public void translate(QueryStatement queryStatement) throws Exception {
        if (queryStatement.isTranslated()) {
            return;
        }
        /**
         * com.tencent.supersonic.headless.core.translator.parser.QueryParser=\
         *     com.tencent.supersonic.headless.core.translator.parser.SqlVariableParser,\
         *        Objects.nonNull(queryStatement.getStructQuery()) && !queryStatement.getIsS2SQL();
         *     com.tencent.supersonic.headless.core.translator.parser.StructQueryParser,\
         *           Objects.nonNull(queryStatement.getStructQuery()) && !queryStatement.getIsS2SQL();
         *     com.tencent.supersonic.headless.core.translator.parser.SqlQueryParser,\
         *          Objects.nonNull(queryStatement.getSqlQuery()) && queryStatement.getIsS2SQL();
         *     com.tencent.supersonic.headless.core.translator.parser.DefaultDimValueParser,\
         *         -- 如果where条件无字段&维度字段有默认值,则设置维度条件默认值
         *     com.tencent.supersonic.headless.core.translator.parser.DimExpressionParser,\
         *         -- 如果OntologyQuery 存在维度字段&维度字段有exp,则替换
         *     com.tencent.supersonic.headless.core.translator.parser.MetricExpressionParser,\
         *         -- 如果OntologyQuery 存在指标字段&&指标字段有exp,则替换
         *     com.tencent.supersonic.headless.core.translator.parser.MetricRatioParser,\
         *     com.tencent.supersonic.headless.core.translator.parser.OntologyQueryParser
         */
        for (QueryParser parser : ComponentFactory.getQueryParsers()) {
            if (parser.accept(queryStatement)) {
                log.debug("QueryConverter accept [{}]", parser.getClass().getName());
                parser.parse(queryStatement);
                if (!queryStatement.getStatus().equals(QueryState.SUCCESS)) {
                    break;
                }
            }
        }
        mergeOntologyQuery(queryStatement);

        if (StringUtils.isNotBlank(queryStatement.getSqlQuery().getSimplifiedSql())) {
            queryStatement.setSql(queryStatement.getSqlQuery().getSimplifiedSql());
        }
        if (StringUtils.isBlank(queryStatement.getSql())) {
            throw new RuntimeException("parse exception: " + queryStatement.getErrMsg());
        }

        for (QueryOptimizer optimizer : ComponentFactory.getQueryOptimizers()) {
            if (optimizer.accept(queryStatement)) {
                optimizer.rewrite(queryStatement);
            }
        }
        log.debug("translated query SQL: [{}]",
                StringUtils.normalizeSpace(queryStatement.getSql()));
    }

    /**
     * 分层架构设计
     *  内部 SQL（Inner SQL）：由 OntologyQueryParser 生成，代表基于本体模型的原始数据查询
     *  外部 SQL（Outer SQL）：由其他解析器（如 SqlQueryParser、StructQueryParser）生成，代表用户最终的查询需求
     * 设计目的
     *  解耦查询逻辑
     *      内部 SQL 专注于数据模型层面的查询构建
     *      外部 SQL 处理用户具体的查询条件、排序、限制等
     *  支持复杂查询场景
     *      允许在内部 SQL 中进行数据聚合、关联等操作
     *      外部 SQL 可以在此基础上进行进一步筛选和处理
     *  数据库兼容性
     *      根据不同数据库对 WITH 子句的支持情况，灵活选择合并策略
     *      提供统一的查询接口，屏蔽底层数据库差异
     *
     内部 SQL：处理数据模型和指标计算
     SELECT user_id, SUM(order_amount) as total_amount
     FROM order_table
     GROUP BY user_id

     -- 外部 SQL：处理用户具体查询需求
     SELECT * FROM v_metric_tb_tmp
     WHERE total_amount > 1000
     ORDER BY total_amount DESC
     LIMIT 10

     -- 最终合并结果
     WITH v_metric_tb_tmp AS (
     SELECT user_id, SUM(order_amount) as total_amount
     FROM order_table
     GROUP BY user_id
     )
     SELECT * FROM v_metric_tb_tmp
     WHERE total_amount > 1000
     ORDER BY total_amount DESC
     LIMIT 10
     * @param queryStatement
     * @throws Exception
     */
    private void mergeOntologyQuery(QueryStatement queryStatement) throws Exception {
        OntologyQuery ontologyQuery = queryStatement.getOntologyQuery();
        if (Objects.isNull(ontologyQuery) || StringUtils.isBlank(ontologyQuery.getSql())) {
            throw new Exception(String.format("parse ontology sql [%s] error [%s]",
                    StringUtils.normalizeSpace(queryStatement.getSqlQuery().getSql()),
                    queryStatement.getErrMsg()));
        }
        log.info("parse with ontologyQuery fields: [{}]", ontologyQuery.getFields());

        SqlQuery sqlQuery = queryStatement.getSqlQuery();
        //外部SQL查询语句
        String ontologyOuterSql = sqlQuery.getSql();
        //内部表名（通常是临时表名）
        String ontologyInnerTable = sqlQuery.getTable();
        //本体查询生成的内部SQL
        String ontologyInnerSql = ontologyQuery.getSql();

        //创建表名到SQL的映射对 Pair<表名, SQL>
        //将内部表和内部SQL组成映射关系
        List<Pair<String, String>> tables = new ArrayList<>();
        tables.add(Pair.of(ontologyInnerTable, ontologyInnerSql));
        String finalSql = null;
        if (sqlQuery.isSupportWith()) {
            EngineType engineType = queryStatement.getOntology().getDatabaseType();
            if (!SqlMergeWithUtils.hasWith(engineType, ontologyOuterSql)) {
                finalSql = "with " +
                        tables.stream()
                        .map(t -> String.format("%s as (%s)", t.getLeft(), t.getRight()))
                        .collect(Collectors.joining(",")) + "\n" + ontologyOuterSql;
            } else {
                List<String> withTableList =
                        tables.stream().map(Pair::getLeft).collect(Collectors.toList());
                List<String> withSqlList =
                        tables.stream().map(Pair::getRight).collect(Collectors.toList());
                finalSql = SqlMergeWithUtils.mergeWith(engineType, ontologyOuterSql, withSqlList,
                        withTableList);
            }
        } else {
            for (Pair<String, String> tb : tables) {
                finalSql = StringUtils.replace(ontologyOuterSql, tb.getLeft(),
                        "(" + tb.getRight() + ") " + (sqlQuery.isWithAlias() ? "" : tb.getLeft()),
                        -1);
            }
        }
        queryStatement.setSql(finalSql);
    }

}
