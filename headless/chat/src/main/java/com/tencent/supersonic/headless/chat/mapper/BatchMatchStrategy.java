package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.headless.api.pojo.response.S2Term;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.MapResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 只有EmbeddingMatchStrategy 继承
 * 
 * @param <T>
 */
@Service
@Slf4j
public abstract class BatchMatchStrategy<T extends MapResult> extends BaseMatchStrategy<T> {

    @Autowired
    protected MapperConfig mapperConfig;

    @Override
    public List<T> detect(ChatQueryContext chatQueryContext, List<S2Term> terms,
            Set<Long> detectDataSetIds) {

        String text = chatQueryContext.getRequest().getQueryText();
        Set<String> detectSegments = new HashSet<>();

        // 为提高向量召回效率, 按指定长度进行向量语义召回 默认:3
        int embeddingTextSize = Integer
                .valueOf(mapperConfig.getParameterValue(MapperConfig.EMBEDDING_MAPPER_TEXT_SIZE));
        // 为提高向量召回效率, 按指定每步长度进行召回 默认2
        int embeddingTextStep = Integer
                .valueOf(mapperConfig.getParameterValue(MapperConfig.EMBEDDING_MAPPER_TEXT_STEP));

        for (int startIndex = 0; startIndex < text.length(); startIndex += embeddingTextStep) {
            int endIndex = Math.min(startIndex + embeddingTextSize, text.length());
            String detectSegment = text.substring(startIndex, endIndex).trim();
            detectSegments.add(detectSegment);
        }
        return detectByBatch(chatQueryContext, detectDataSetIds, detectSegments);
    }

    public abstract List<T> detectByBatch(ChatQueryContext chatQueryContext,
            Set<Long> detectDataSetIds, Set<String> detectSegments);

    public static void main(String[] args) {
        String text = "访问过超音数的部门有哪些";
        Set<String> detectSegments = new HashSet<>();

        // 为提高向量召回效率, 按指定长度进行向量语义召回 默认:3
        int embeddingTextSize = 3;
        // 为提高向量召回效率, 按指定每步长度进行召回 默认2
        int embeddingTextStep = 2;

        for (int startIndex = 0; startIndex < text.length(); startIndex += embeddingTextStep) {
            int endIndex = Math.min(startIndex + embeddingTextSize, text.length());
            String detectSegment = text.substring(startIndex, endIndex).trim();
            /**
             * startIndex:0 endIndex:3 detectSegment:访问过
             * startIndex:2 endIndex:5 detectSegment:过超音
             * startIndex:4 endIndex:7 detectSegment:音数的
             * startIndex:6 endIndex:9 detectSegment:的部门
             * startIndex:8 endIndex:11 detectSegment:门有哪
             * startIndex:10 endIndex:12 detectSegment:哪些
             */
            System.out.println("startIndex:"+startIndex+" endIndex:"+endIndex+" detectSegment:"+detectSegment);
            detectSegments.add(detectSegment);
        }

    }
}
