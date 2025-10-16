package com.tencent.supersonic.headless.core.translator.parser;

import com.tencent.supersonic.common.jsqlparser.SqlReplaceHelper;
import com.tencent.supersonic.common.jsqlparser.SqlSelectHelper;
import com.tencent.supersonic.headless.api.pojo.Measure;
import com.tencent.supersonic.headless.api.pojo.enums.MetricDefineType;
import com.tencent.supersonic.headless.api.pojo.response.MetricSchemaResp;
import com.tencent.supersonic.headless.api.pojo.response.SemanticSchemaResp;
import com.tencent.supersonic.headless.core.pojo.OntologyQuery;
import com.tencent.supersonic.headless.core.pojo.QueryStatement;
import com.tencent.supersonic.headless.core.pojo.SqlQuery;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.*;

/**
 * This parser replaces metric bizName in the S2SQL with calculation expression (if configured).
 */
@Component("MetricExpressionParser")
@Slf4j
public class MetricExpressionParser implements QueryParser {
    @Override
    public boolean accept(QueryStatement queryStatement) {
        return Objects.nonNull(queryStatement.getSqlQuery())
                && Objects.nonNull(queryStatement.getOntologyQuery())
                && StringUtils.isNotBlank(queryStatement.getSqlQuery().getSql())
                && !CollectionUtils.isEmpty(queryStatement.getOntologyQuery().getMetrics());
    }

    @Override
    public void parse(QueryStatement queryStatement) throws Exception {

        SemanticSchemaResp semanticSchema = queryStatement.getSemanticSchema();
        SqlQuery sqlQuery = queryStatement.getSqlQuery();
        OntologyQuery ontologyQuery = queryStatement.getOntologyQuery();

        Map<String, String> bizName2Expr = getMetricExpressions(semanticSchema, ontologyQuery);
        if (!CollectionUtils.isEmpty(bizName2Expr)) {
            String sql = SqlReplaceHelper.replaceSqlByExpression(sqlQuery.getTable(),
                    sqlQuery.getSql(), bizName2Expr);
            sqlQuery.setSql(sql);
        }
    }

    /**
     * 构建标签bizName 和 表达式 映射关系&返回
     * @param semanticSchema
     * @param ontologyQuery
     * @return
     */
    private Map<String, String> getMetricExpressions(SemanticSchemaResp semanticSchema,OntologyQuery ontologyQuery) {

        List<MetricSchemaResp> allMetrics = semanticSchema.getMetrics();
        Set<MetricSchemaResp> queryMetrics = ontologyQuery.getMetrics();
        Set<String> queryFields = ontologyQuery.getFields();
        log.debug("begin to generateDerivedMetric {} [{}]", queryMetrics);

        Set<String> allFields = new HashSet<>();
        // 收集数据模型中的所有度量bizName与度量的map
        Map<String, Measure> allMeasures = new HashMap<>();
        semanticSchema.getModelResps().forEach(modelResp -> {
            allFields.addAll(modelResp.getFieldList());
            if (modelResp.getModelDetail().getMeasures() != null) {
                modelResp.getModelDetail().getMeasures()
                        .forEach(measure -> allMeasures.put(measure.getBizName(), measure));
            }
        });

        Map<String, String> visitedMetrics = new HashMap<>();
        Map<String, String> metric2Expr = new HashMap<>();
        for (MetricSchemaResp queryMetric : queryMetrics) {
    /**
     * 例如:
     * 查询指标[指标定义类型:FIELD,指标类型:DERIVED] name=访问用户数 bizName=uv,expr=count(distinct user_name)
     *      直接返回 count(distinct user_name)
     * 查询指标[指标定义类型:FIELD,指标类型:DERIVED] name=访问次数 bizName=pv,expr=count(1)
     *      直接返回 count(1)
     *
     * 查询指标[指标定义类型:MEASURE,指标类型:ATOMIC] name=停留时长 bizName=stay_hours,expr=stay_hours
     *      通过数据模型详情中的度量构建 "%s (%s) 聚合表达式返回
     *
     * 查询指标[指标定义类型:METRIC,指标类型:DERIVED] name=人均访问次数 bizName=pv_avg,expr=pv/uv
     *      其中pv/uv 有两个字段pv、uv 则递归构建字段表达式(通过map结构收集),最后替换当前查询指标表达式
     *      返回 count(1)/count(distinct user_name)
     *
     */
            String fieldExpr = buildFieldExpr(allMetrics, allMeasures,
                    queryMetric.getExpr(),
                    queryMetric.getMetricDefineType(),
                    visitedMetrics);
            // add all fields referenced in the expression
            queryMetric.getFields().addAll(SqlSelectHelper.getFieldsFromExpr(fieldExpr));
            queryFields.addAll(queryMetric.getFields());
            if (!queryMetric.getBizName().equals(fieldExpr)) {
                metric2Expr.put(queryMetric.getBizName(), fieldExpr);
            }
        }

        return metric2Expr;
    }

    private String buildFieldExpr(
            final List<MetricSchemaResp> metricResps,// 所有指标
            final Map<String, Measure> allMeasures, // 数据模型详情中的度量bizName -- 数据模型详情中的度量
            final String metricExpr, // ·查询指标·的表达式
            final MetricDefineType metricDefineType, //·查询指标·的指标定义类型
            Map<String, String> visitedMetric // 针对METRIC指标定义类型的指标,收集表达式内的各个字段名和对应的表达式
    ) {
        Set<String> fields = SqlSelectHelper.getFieldsFromExpr(metricExpr);
        if (!CollectionUtils.isEmpty(fields)) {
            Map<String, String> replace = new HashMap<>();
            for (String field : fields) {
                switch (metricDefineType) {
                    case METRIC:
                        // if defineType=METRIC, field should be the bizName of its parent metric
                        Optional<MetricSchemaResp> metricItem = metricResps.stream()
                                .filter(m -> m.getBizName().equalsIgnoreCase(field)).findFirst();
                        if (metricItem.isPresent()) {
                            if (visitedMetric.keySet().contains(field)) {
                                replace.put(field, visitedMetric.get(field));
                                break;
                            }
                            replace.put(field,
                                    buildFieldExpr(metricResps, allMeasures,
                                            metricItem.get().getExpr(),
                                            metricItem.get().getMetricDefineType(), visitedMetric));
                            visitedMetric.put(field, replace.get(field));
                        }
                        break;
                    case MEASURE:
                        // if defineType=MEASURE, field should be the bizName of its measure
                        if (allMeasures.containsKey(field)) {
                            Measure measure = allMeasures.get(field);
                            String expr = metricExpr;
                            if (StringUtils.isNotBlank(measure.getAgg())) {
                                expr = String.format("%s (%s)", measure.getAgg(), metricExpr);
                            }
                            replace.put(field, expr);
                        }
                        break;
                    case FIELD:
                    default:
                        break;
                }
            }
            if (!CollectionUtils.isEmpty(replace)) {
                String expr = SqlReplaceHelper.replaceExpression(metricExpr, replace);
                log.debug("derived metric {}->{}", metricExpr, expr);
                return expr;
            }
        }
        return metricExpr;
    }

}
