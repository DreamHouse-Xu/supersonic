package com.tencent.supersonic.headless.server.service.impl;

import com.tencent.supersonic.common.pojo.enums.DictWordType;
import com.tencent.supersonic.headless.api.pojo.SchemaElement;
import com.tencent.supersonic.headless.api.pojo.SchemaElementType;
import com.tencent.supersonic.headless.api.pojo.SemanticSchema;
import com.tencent.supersonic.headless.chat.knowledge.DictWord;
import com.tencent.supersonic.headless.chat.knowledge.KnowledgeBaseService;
import com.tencent.supersonic.headless.chat.knowledge.builder.WordBuilderFactory;
import com.tencent.supersonic.headless.server.service.SchemaService;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@Data
public class DictWordService {

    @Autowired
    private SchemaService schemaService;
    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    private List<DictWord> preDictWords = new ArrayList<>();

    /**
     * case1::::项目启动完成后,执行一遍:DictionaryReloadTask implements CommandLineRunner
     * case2::::实时添加一个词典的时候,触发
     * 全量热更新词典
     */
    public void loadDictWord() {
        List<DictWord> dictWords = getAllDictWords();
        setPreDictWords(dictWords);
        knowledgeBaseService.reloadAllData(dictWords);
    }

    /**
     * 全量热更新词典--增加对比全量词典功能
     * DictionaryReloadTask.reloadKnowledge 每分钟定时执行
     */
    public void reloadDictWord() {
        long startTime = System.currentTimeMillis();
        List<DictWord> dictWords = getAllDictWords();
        List<DictWord> preDictWords = getPreDictWords();
        if (org.apache.commons.collections.CollectionUtils.isEqualCollection(dictWords,
                preDictWords)) {
            log.debug("Dictionary hasn't been reloaded.");
            return;
        }
        setPreDictWords(dictWords);
        knowledgeBaseService.reloadAllData(getAllDictWords());
        long duration = System.currentTimeMillis() - startTime;
        log.info("Dictionary has been regularly reloaded in {} milliseconds", duration);
    }

    /**
     * 这个的维度、指标等 获取 词条会返回多条(
     * 其中有多个别名词条、
     * reversed反转词条
     *  --支持后缀检索(例如:“苹果手机”,关键字“手机”,能检索到“苹果手机”
     *  原理:词条单词“苹果手机”--reversed-->“机手果苹”,检索关键字“手机”--reversed-->“机手”,然后检索 ))
     * 正常词条
     * @return
     */
    public List<DictWord> getAllDictWords() {
        SemanticSchema semanticSchema = schemaService.getSemanticSchema();

        List<DictWord> words = new ArrayList<>();
        //1- 维度name nature:_{modelId}_{dimId}_dimension 词频100000L
        //2- 维度别名  nature:_{modelId}_{dimId}_dimension 词频100000L
        //3- reverse维度name  nature:_{modelId}_{dimId}_suffix_dimension 词频100000L
        addWordsByType(DictWordType.DIMENSION, semanticSchema.getDimensions(), words);
        //同维度 词性后缀:metric
        addWordsByType(DictWordType.METRIC, semanticSchema.getMetrics(), words);
        //1- 维度List<DimValueMap> 中的bizName+alias列表每个词汇 nature:_{modelId}_{dimId} 词频100000L
        addWordsByType(DictWordType.VALUE, semanticSchema.getDimensionValues(), words);
        addWordsByType(DictWordType.TERM, semanticSchema.getTerms(), words);
        return words;
    }

    public List<DictWord> getDimDictWords(Set<Long> dimIds) {
        SemanticSchema semanticSchema = schemaService.getSemanticSchema();
        List<SchemaElement> requiredDims = semanticSchema.getDimensionValues().stream()
                .filter(dim -> dimIds.contains(dim.getId())).collect(Collectors.toList());
        List<DictWord> words = new ArrayList<>();
        addWordsByType(DictWordType.VALUE, requiredDims, words);
        return words;
    }

    private void addWordsByType(DictWordType value, List<SchemaElement> metas,
            List<DictWord> natures) {
        metas = distinct(metas);
        List<DictWord> natureList = WordBuilderFactory.get(value).getDictWords(metas);
        log.debug("nature type:{} , nature size:{}", value.name(), natureList.size());
        natures.addAll(natureList);
    }

    private List<SchemaElement> distinct(List<SchemaElement> metas) {
        if (CollectionUtils.isEmpty(metas)) {
            return metas;
        }
        if (SchemaElementType.TERM.equals(metas.get(0).getType())) {
            return metas;
        }
        return metas.stream()
                .collect(
                        Collectors.toMap(SchemaElement::getId, Function.identity(), (e1, e2) -> e1))
                .values().stream().collect(Collectors.toList());
    }
}
