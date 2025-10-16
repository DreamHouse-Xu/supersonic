package com.tencent.supersonic.headless.chat.query.llm.s2sql;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class LLMResp {
    // 用户输入查询的文本
    private String query;

    private String sideInfo;
    // 数据集名称
    private String dataSet;

    private String schema;
    //经过自一致性算法后得出的频次最大的sql,这是过程数据
    private String sqlOutput;

    private List<String> fields;
    //key:大模型返回的sql,value:(sqlWeight:对应key的频次,List<Text2SQLExemplar> fewShots: 对应频次最高的sql使用的示例数据)
    // 这是过程数据,最终的sql是要对词集合进行语义去重&检查sql有效性,获取最大的得分LLMSqlResp.sqlWeight对应的key(sql)
    // 如果样例数据列表有多批次,这里就会有多条数据,现在默认配置是1批样例数据--所以只有一条数据
    private Map<String, LLMSqlResp> sqlRespMap;
}
