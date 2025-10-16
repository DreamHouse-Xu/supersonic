package com.tencent.supersonic.chat.server.util;

import com.tencent.supersonic.chat.api.pojo.request.ChatParseReq;
import com.tencent.supersonic.chat.server.pojo.ParseContext;
import com.tencent.supersonic.common.pojo.enums.Text2SQLType;
import com.tencent.supersonic.common.util.BeanMapper;
import com.tencent.supersonic.headless.api.pojo.request.QueryNLReq;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

public class QueryReqConverter {

    /**
     * 1- 数据集id列表设置:
     *     如果parseContext.ChatParseReq 有指定数据集id,则构建单个数据集id列表,否则使用agent中的数据集id列表
     * @param parseContext
     * @return
     */
    public static QueryNLReq buildQueryNLReq(ParseContext parseContext) {
        QueryNLReq queryNLReq = new QueryNLReq();
        // ChatParseReq.builder()
        // .chatId(chatId)
        // .agentId(agentId)
        // .queryText(queryText)
        // .user(defaultUser)
        // .disableLLM(true).build()
        BeanMapper.mapper(parseContext.getRequest(), queryNLReq);
        // 样例为false:Text2SQLType.ONLY_RULE,总共有:ONLY_RULE, LLM_OR_RULE, NONE;
        queryNLReq.setText2SQLType(
                parseContext.enableLLM() ? Text2SQLType.LLM_OR_RULE : Text2SQLType.ONLY_RULE);
        queryNLReq.setDataSetIds(getDataSetIds(parseContext));
        queryNLReq.setChatAppConfig(parseContext.getAgent().getChatAppConfig());
        queryNLReq.setSelectedParseInfo(parseContext.getRequest().getSelectedParse());
        return queryNLReq;
    }

    private static Set<Long> getDataSetIds(ParseContext parseContext) {
        ChatParseReq chatParseReq = parseContext.getRequest();
        // 通过agent 中的tool_config 获取所有datasetIds集合
        Set<Long> dataSetIds = parseContext.getAgent().getDataSetIds();
        Long requestDataSetId = chatParseReq.getDataSetId();

        // 如果上下文中的请求datasetId没有,则返回agent中的datasetIds集合
        if (Objects.nonNull(requestDataSetId)) {
            if (CollectionUtils.isEmpty(dataSetIds)) {
                return Collections.singleton(requestDataSetId);
            }
            // 这里为什么要remove?
            // 不能完全信任ParseContext中用户请求的datasetIds,以数据库中agent中的tool_config中的dataSetIds为准
            dataSetIds.removeIf(dataSetId -> !dataSetId.equals(requestDataSetId));
        }
        return dataSetIds;
    }
}
