package com.tencent.supersonic.chat.server.plugin.recognize.embedding;

import com.google.common.collect.Lists;
import com.tencent.supersonic.chat.server.plugin.ChatPlugin;
import com.tencent.supersonic.chat.server.plugin.ParseMode;
import com.tencent.supersonic.chat.server.plugin.PluginManager;
import com.tencent.supersonic.chat.server.plugin.PluginRecallResult;
import com.tencent.supersonic.chat.server.plugin.recognize.PluginRecognizer;
import com.tencent.supersonic.chat.server.pojo.ParseContext;
import com.tencent.supersonic.common.util.ContextUtils;
import dev.langchain4j.store.embedding.Retrieval;
import dev.langchain4j.store.embedding.RetrieveQueryResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.util.CollectionUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** EmbeddingRecallParser is an implementation of a recall plugin based on Embedding */
@Slf4j
public class EmbeddingRecallRecognizer extends PluginRecognizer {

    public boolean checkPreCondition(ParseContext parseContext) {
        List<ChatPlugin> plugins = getPluginList(parseContext);
        return !CollectionUtils.isEmpty(plugins);
    }

    public PluginRecallResult recallPlugin(ParseContext parseContext) {
        String text = parseContext.getRequest().getQueryText();
        // 以用户输入文本--向量检索所有插件问题 找出其中 !!!!一个
        List<Retrieval> embeddingRetrievals = embeddingRecall(text);
        if (CollectionUtils.isEmpty(embeddingRetrievals)) {
            return null;
        }
        // 获取当前agent中配置的插件列表
        List<ChatPlugin> plugins = getPluginList(parseContext);
        // 当前agent中的插件类表 转换成插件id 与 插件的映射关系
        Map<Long, ChatPlugin> pluginMap = plugins.stream().collect(Collectors.toMap(ChatPlugin::getId, p -> p));
        for (Retrieval embeddingRetrieval : embeddingRetrievals) {
            // 以用户输入文本--向量检索所有插件问题 的一个结果,
            // embeddingRetrieval.getId()==插件id,是否属于当前agent中的插件类表id中
            ChatPlugin plugin = pluginMap.get(Long.parseLong(embeddingRetrieval.getId()));
            if (plugin == null) {
                continue;
            }
            //方法用于解析插件是否匹配当前查询上下文
            //会触发一次对"用户输入文本"进行 schema Mapping ,得出mapInfo:<数据集id-schemaMatch列表>
            // 通过插件配置的数据集(有可能全选、有可能指定某几个数据集)
            // 以及它的ParamOption.ParamType.SEMANTIC语义类型的参数选项elemenntId都存在于  schemaMatch中VALUE||ID类型的维度id
            Pair<Boolean, Set<Long>> pair = PluginManager.resolve(plugin, parseContext);
            log.info("embedding plugin resolve: {}", pair);
            if (pair.getLeft()) {
                Set<Long> dataSetList = pair.getRight();
                if (CollectionUtils.isEmpty(dataSetList)) {
                    continue;
                }
                plugin.setParseMode(ParseMode.EMBEDDING_RECALL);
                double similarity = embeddingRetrieval.getSimilarity();
                double score = parseContext.getRequest().getQueryText().length() * similarity;
                return PluginRecallResult.builder()
                        .plugin(plugin)
                        .dataSetIds(dataSetList)
                        .score(score)
                        .distance(similarity).build();
            }
        }
        return null;
    }

    public List<Retrieval> embeddingRecall(String embeddingText) {
        try {
            PluginManager pluginManager = ContextUtils.getBean(PluginManager.class);
            //插件问题列表 向量集--preset_query_collection 对应的向量 检索相似问题
            RetrieveQueryResult embeddingResp = pluginManager.recognize(embeddingText);

            List<Retrieval> embeddingRetrievals = embeddingResp.getRetrieval();
            if (!CollectionUtils.isEmpty(embeddingRetrievals)) {
                embeddingRetrievals = embeddingRetrievals.stream()
                        .sorted(Comparator.comparingDouble(o -> Math.abs(o.getSimilarity())))
                        .collect(Collectors.toList());
                embeddingResp.setRetrieval(embeddingRetrievals);
            }
            return embeddingRetrievals;
        } catch (Exception e) {
            log.warn("get embedding result error ", e);
        }
        return Lists.newArrayList();
    }
}
