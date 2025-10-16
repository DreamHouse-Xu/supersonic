package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.headless.api.pojo.response.S2Term;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.MapResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public abstract class SingleMatchStrategy<T extends MapResult> extends BaseMatchStrategy<T> {
    @Autowired
    protected MapperConfig mapperConfig;
    @Autowired
    protected MapperHelper mapperHelper;

    /**
     * BaseMatchStrategy.match(ChatQueryContext chatQueryContext, List<S2Term> terms,Set<Long> detectDataSetIds)
     *
     * @param chatQueryContext
     * @param terms  这个terms 是经过以下逻辑处理后的,见BaseMapper.getMatches
     *          String queryText = chatQueryContext.getRequest().getQueryText();
     *         // 对输入字符串进行分词,然后针对分词结果的词性中数据模型id转换为数据集id,转换成s2term类对象集合返回
     *         List<S2Term> terms = HanlpHelper.getTerms(queryText, chatQueryContext.getModelIdToDataSetIds());
     *         // 过滤出 只保留指定datasetid集合的分词汇集合
     *         terms = HanlpHelper.getTerms(terms, chatQueryContext.getRequest().getDataSetIds());
     * @param detectDataSetIds
     * @return
     */
    public List<T> detect(ChatQueryContext chatQueryContext, List<S2Term> terms,
            Set<Long> detectDataSetIds) {
        // Key: 词元在文本中的偏移位置offset、 Value: 词元的长度（字符数）len
        Map<Integer, Integer> regOffsetToLength = mapperHelper.getRegOffsetToLength(terms);
        String text = chatQueryContext.getRequest().getQueryText();
        Set<T> results = ConcurrentHashMap.newKeySet();
        List<Callable<Void>> tasks = new ArrayList<>();

        for (int startIndex = 0; startIndex <= text.length() - 1;) {
            for (int index = startIndex; index <= text.length();) {
                // 根据给定的索引位置startIndex，找到该位置所属的词元偏移位置
                int offset = mapperHelper.getStepOffset(terms, startIndex);
                // getStepIndex:
                // 如果regOffsetToLength中的key(即offset)==当前index 有值(分词后的词汇),则跳过词汇长度
                index = mapperHelper.getStepIndex(regOffsetToLength, index);
                if (index <= text.length()) {
                    // mapperHelper.getStepIndex最终的目的是,
                    // 在startIndex作为开始index(include),index作为结束index(exclude),index遇到词汇时,跳过该词汇长度 截取字符串
                    String detectSegment = text.substring(startIndex, index).trim();
                    Callable<Void> task = createTask(chatQueryContext, detectDataSetIds,detectSegment, offset, results);
                    tasks.add(task);
                }
            }
            startIndex = mapperHelper.getStepIndex(regOffsetToLength, startIndex);
        }
        executeTasks(tasks);
        return new ArrayList<>(results);
    }

    private Callable<Void> createTask(ChatQueryContext chatQueryContext, Set<Long> detectDataSetIds,
            String detectSegment, int offset, Set<T> results) {
        return () -> {
            List<T> oneRoundResults = detectByStep(chatQueryContext, detectDataSetIds, detectSegment, offset);
            synchronized (results) {
                selectResultInOneRound(results, oneRoundResults);
            }
            return null;
        };
    }

    public abstract List<T> detectByStep(ChatQueryContext chatQueryContext,
            Set<Long> detectDataSetIds, String detectSegment, int offset);
}
