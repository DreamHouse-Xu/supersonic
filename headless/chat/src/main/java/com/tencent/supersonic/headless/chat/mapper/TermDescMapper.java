package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.common.util.DeepCopyUtil;
import com.tencent.supersonic.headless.api.pojo.SchemaElement;
import com.tencent.supersonic.headless.api.pojo.SchemaMapInfo;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.utils.ComponentFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;

import java.util.List;

/**
 * A mapper that map the description of the term.
 */
@Slf4j
public class TermDescMapper extends BaseMapper {
    //只有当存在待处理的术语描述且尚未进行过描述映射时，才接受该映射任务,这种设计防止了无限递归和重复处理的问
    @Override
    public boolean accept(ChatQueryContext chatQueryContext) {
        return !(CollectionUtils.isEmpty(chatQueryContext.getMapInfo().getTermDescriptionToMap())//确保存在需要映射的术语描述列表，避免空列表处理
                || chatQueryContext.getRequest().isDescriptionMapped());//isDescriptionMapped:避免对已经完成描述映射的请求进行重复处理
    }

    @Override
    public void doMap(ChatQueryContext chatQueryContext) {
        List<SchemaElement> termElements = chatQueryContext.getMapInfo().getTermDescriptionToMap();
        for (SchemaElement schemaElement : termElements) {
            ChatQueryContext queryCtx =
                    buildQueryContext(chatQueryContext, schemaElement.getDescription());
            ComponentFactory.getSchemaMappers().forEach(mapper -> mapper.map(queryCtx));
            chatQueryContext.getMapInfo().addMatchedElements(queryCtx.getMapInfo());
        }
    }

    private static ChatQueryContext buildQueryContext(ChatQueryContext chatQueryContext,
            String queryText) {
        ChatQueryContext queryContext = DeepCopyUtil.deepCopy(chatQueryContext);
        queryContext.getRequest().setQueryText(queryText);
        queryContext.setMapInfo(new SchemaMapInfo());
        queryContext.setSemanticSchema(chatQueryContext.getSemanticSchema());
        queryContext.setModelIdToDataSetIds(chatQueryContext.getModelIdToDataSetIds());
        queryContext.setChatWorkflowState(chatQueryContext.getChatWorkflowState());
        queryContext.getRequest().setDescriptionMapped(true);//防止递归处理,防止在处理术语描述时再次触发 TermDescMapper
        return queryContext;
    }
}
