package com.tencent.supersonic.headless.core.translator.parser;

import com.tencent.supersonic.headless.core.pojo.Ontology;
import com.tencent.supersonic.headless.core.pojo.QueryStatement;
import com.tencent.supersonic.headless.core.translator.parser.calcite.S2CalciteSchema;
import com.tencent.supersonic.headless.core.translator.parser.calcite.SqlBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * This parser generates inner sql statement for the ontology query, which would be selected by the
 * parsed sql query.
 * . 技术特点
 * 使用Calcite框架进行SQL构建
 * 支持运行时优化选项配置
 * 基于数据集ID生成唯一的Schema键值
 * 这个类是连接语义层查询和物理SQL执行的重要桥梁，负责将高层的本体查询转换为可执行的SQL语句
 */
@Component("OntologyQueryParser")
@Slf4j
public class OntologyQueryParser implements QueryParser {

    @Override
    public boolean accept(QueryStatement queryStatement) {
        return Objects.nonNull(queryStatement.getOntologyQuery());
    }

    @Override
    public void parse(QueryStatement queryStatement) throws Exception {
        Ontology ontology = queryStatement.getOntology();
        //构建语义Schema
        S2CalciteSchema semanticSchema = S2CalciteSchema.builder()
                //Schema键值（基于数据集ID生成）
                .schemaKey("DATASET_" + queryStatement.getDataSetId())
                //本体（Ontology）信息
                .ontology(ontology)
                //运行时选项（时间范围、优化开关等）
                .runtimeOptions(RuntimeOptions.builder().minMaxTime(queryStatement.getMinMaxTime())
                        .enableOptimize(queryStatement.getEnableOptimize()).build())
                .build();
        SqlBuilder sqlBuilder = new SqlBuilder(semanticSchema);
        String sql = sqlBuilder.buildOntologySql(queryStatement);
        queryStatement.getOntologyQuery().setSql(sql);
    }

}
