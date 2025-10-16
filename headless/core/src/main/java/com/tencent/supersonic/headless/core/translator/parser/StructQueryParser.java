package com.tencent.supersonic.headless.core.translator.parser;

import com.tencent.supersonic.common.util.ContextUtils;
import com.tencent.supersonic.headless.core.pojo.QueryStatement;
import com.tencent.supersonic.headless.core.pojo.SqlQuery;
import com.tencent.supersonic.headless.core.pojo.StructQuery;
import com.tencent.supersonic.headless.core.utils.SqlGenerateUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * This parser converts struct semantic query into sql query by generating S2SQL based on structured
 * semantic information.
 */
@Component("StructQueryParser")
@Slf4j
public class StructQueryParser implements QueryParser {

    @Override
    public boolean accept(QueryStatement queryStatement) {
        return Objects.nonNull(queryStatement.getStructQuery()) && !queryStatement.getIsS2SQL();
    }

    /**
     * 结构化查询,解析出来语义sql & setIsS2SQL(true)
     * @param queryStatement
     * @throws Exception
     */
    @Override
    public void parse(QueryStatement queryStatement) throws Exception {
        SqlGenerateUtils sqlGenerateUtils = ContextUtils.getBean(SqlGenerateUtils.class);
        StructQuery structQuery = queryStatement.getStructQuery();
        // 初始化数据集 table名称,默认为 t_ds_temp
        String dsTable = queryStatement.getDataSetName();
        if (Objects.isNull(dsTable)) {
            dsTable = "t_ds_temp";
        }
        SqlQuery sqlQuery = new SqlQuery();
        sqlQuery.setTable(dsTable);
        String sql = String.format("select %s from %s %s %s %s %s",
                sqlGenerateUtils.getSelect(structQuery), dsTable,
                sqlGenerateUtils.generateWhere(structQuery, null),
                sqlGenerateUtils.getGroupBy(structQuery),
                sqlGenerateUtils.getOrderBy(structQuery),
                sqlGenerateUtils.getLimit(structQuery));
        // 如果不支持 with,表名增加别名t0,where条件去掉????
        if (!sqlGenerateUtils.isSupportWith(queryStatement.getOntology().getDatabaseType(),
                queryStatement.getOntology().getDatabaseVersion())) {
            sqlQuery.setSupportWith(false);
            sql = String.format("select %s from %s t0 %s %s %s",
                    sqlGenerateUtils.getSelect(structQuery), dsTable,
                    sqlGenerateUtils.getGroupBy(structQuery),
                    sqlGenerateUtils.getOrderBy(structQuery),
                    sqlGenerateUtils.getLimit(structQuery));
        }
        sqlQuery.setSql(sql);
        queryStatement.setSqlQuery(sqlQuery);
        queryStatement.setIsS2SQL(true);

        log.info("parse structQuery [{}] ", queryStatement.getSqlQuery());
    }

}
