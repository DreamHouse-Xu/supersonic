package com.tencent.supersonic.headless.core.translator.parser;

import com.tencent.supersonic.headless.api.pojo.enums.ModelDefineType;
import com.tencent.supersonic.headless.api.pojo.response.ModelResp;
import com.tencent.supersonic.headless.api.pojo.response.SemanticSchemaResp;
import com.tencent.supersonic.headless.core.pojo.QueryStatement;
import com.tencent.supersonic.headless.core.utils.SqlVariableParseUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;

@Slf4j
@Component("SqlVariableParser")
public class SqlVariableParser implements QueryParser {

    @Override
    public boolean accept(QueryStatement queryStatement) {
        return Objects.nonNull(queryStatement.getStructQuery()) && !queryStatement.getIsS2SQL();
    }

    /**
     * 针对数据模型 定义为 SQL查询方式的,进行sql变量赋值给本体
     * @param queryStatement
     */
    @Override
    public void parse(QueryStatement queryStatement) {
        SemanticSchemaResp semanticSchemaResp = queryStatement.getSemanticSchema();
        List<ModelResp> modelResps = semanticSchemaResp.getModelResps();
        if (CollectionUtils.isEmpty(modelResps)) {
            return;
        }
        for (ModelResp modelResp : modelResps) {
            if (ModelDefineType.SQL_QUERY.getName().equalsIgnoreCase(modelResp.getModelDetail().getQueryType())) {
                String sqlParsed = SqlVariableParseUtils.parse(
                                modelResp.getModelDetail().getSqlQuery(),
                                modelResp.getModelDetail().getSqlVariables(),
                                queryStatement.getStructQuery().getParams());
                // 通过数据模型bizName获取本体数据模型中的详情&设置替换变量后的sql
                ModelResp dataModel =
                        queryStatement.getOntology().getModelMap().get(modelResp.getBizName());
                dataModel.getModelDetail().setSqlQuery(sqlParsed);
            }
        }
    }
}
