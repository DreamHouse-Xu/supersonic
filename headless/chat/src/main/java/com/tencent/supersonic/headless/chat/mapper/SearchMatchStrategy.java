package com.tencent.supersonic.headless.chat.mapper;

import com.google.common.collect.Lists;
import com.tencent.supersonic.headless.api.pojo.response.S2Term;
import com.tencent.supersonic.headless.chat.ChatQueryContext;
import com.tencent.supersonic.headless.chat.knowledge.HanlpMapResult;
import com.tencent.supersonic.headless.chat.knowledge.KnowledgeBaseService;
import com.tencent.supersonic.headless.chat.knowledge.SearchService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SearchMatchStrategy encapsulates a concrete matching algorithm executed during search process.
 */
@Service
public class SearchMatchStrategy extends BaseMatchStrategy<HanlpMapResult> {

    private static final int SEARCH_SIZE = 3;

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    @Autowired
    private MapperHelper mapperHelper;

    /**
     * RetrieveServiceImpl.retrieve 调用
     * 对应问答关键字检索
     * @param chatQueryContext
     * @param originals
     * @param detectDataSetIds chatQueryContext.getRequest().getDataSetIds()
     * @return
     */
    @Override
    public Map<MatchText, List<HanlpMapResult>> match(ChatQueryContext chatQueryContext,
            List<S2Term> originals, Set<Long> detectDataSetIds) {
        String text = chatQueryContext.getRequest().getQueryText();
        Map<Integer, Integer> regOffsetToLength = mapperHelper.getRegOffsetToLength(originals);

        List<Integer> detectIndexList = Lists.newArrayList();

        for (Integer index = 0; index < text.length();) {

            if (index < text.length()) {
                detectIndexList.add(index);
            }
            //如果下标index 找到 一个词元,则跳过该词元长度
            Integer regLength = regOffsetToLength.get(index);
            if (Objects.nonNull(regLength)) {
                index = index + regLength;
            } else {
                index++;
            }
        }
        Map<MatchText, List<HanlpMapResult>> regTextMap = new ConcurrentHashMap<>();
        detectIndexList.stream().parallel().forEach(detectIndex -> {
            String regText = text.substring(0, detectIndex);//已处理的前缀部分
            String detectSegment = text.substring(detectIndex);//待搜索的后缀部分

            if (StringUtils.isNotEmpty(detectSegment)) {
                List<HanlpMapResult> hanlpMapResults =
                        knowledgeBaseService.prefixSearch(detectSegment, SearchService.SEARCH_SIZE,
                                chatQueryContext.getModelIdToDataSetIds(), detectDataSetIds);
                List<HanlpMapResult> suffixHanlpMapResults =
                        knowledgeBaseService.suffixSearch(detectSegment, SEARCH_SIZE,
                                chatQueryContext.getModelIdToDataSetIds(), detectDataSetIds);
                hanlpMapResults.addAll(suffixHanlpMapResults);
                MatchText matchText =
                        MatchText.builder().regText(regText).detectSegment(detectSegment).build();
                regTextMap.put(matchText, hanlpMapResults);
            }
        });
        return regTextMap;
    }
}
