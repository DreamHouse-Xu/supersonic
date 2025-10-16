package com.tencent.supersonic.headless.chat.knowledge;

import com.hankcs.hanlp.corpus.tag.Nature;
import com.hankcs.hanlp.dictionary.CoreDictionary;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Dictionary Attribute Util */
public class DictionaryAttributeUtil {
    public static void main(String[] args) {
        // 创建第一个属性对象
        Nature[] natures1 = {Nature.n, Nature.nz};
        int[] frequencies1 = {100, 50};
        String[] originals1 = {"test1", "test2"};
        CoreDictionary.Attribute oldAttr = new CoreDictionary.Attribute(
                natures1, frequencies1, originals1, 150);

        // 创建第二个属性对象
        Nature[] natures2 = {Nature.n, Nature.v};
        int[] frequencies2 = {10, 75};
        String[] originals2 = {"test3", "test4"};
        CoreDictionary.Attribute newAttr = new CoreDictionary.Attribute(
                natures2, frequencies2, originals2, 275);

        // 调用合并方法
        CoreDictionary.Attribute mergedAttr =
                DictionaryAttributeUtil.getAttribute(oldAttr, newAttr);

        // 输出结果
        System.out.println("合并后的属性:");
        for (int i = 0; i < mergedAttr.nature.length; i++) {
            System.out.println("词性: " + mergedAttr.nature[i] +
                    ", 频率: " + mergedAttr.frequency[i]);
        }
        System.out.println("总频率: " + mergedAttr.totalFrequency);
    }


    /**
     * 合并两个词属性,如果词性相同,新的会替换旧的:例如old:(词性)Nature.n~(词频)10,add:(词性)Nature.n-(词频)10
     * 最后根据词频降序排序
     * @param old
     * @param add
     * @return
     */
    public static CoreDictionary.Attribute getAttribute(CoreDictionary.Attribute old,
            CoreDictionary.Attribute add) {
        Map<Nature, Integer> map = new HashMap<>();
        Map<Nature, String> originalMap = new HashMap<>();
        IntStream.range(0, old.nature.length).boxed().forEach(i -> {
            map.put(old.nature[i], old.frequency[i]);
            if (Objects.nonNull(old.originals)) {
                originalMap.put(old.nature[i], old.originals[i]);
            }
        });
        //创建一个从0到add.nature.length（不包含）的整数序列流
        IntStream.range(0, add.nature.length)
                //.boxed() 将原始类型int的流转换为包装类型Integer的对象流
                .boxed().forEach(i -> {
            map.put(add.nature[i], add.frequency[i]);
            if (Objects.nonNull(add.originals)) {
                originalMap.put(add.nature[i], add.originals[i]);
            }
        });
        List<Map.Entry<Nature, Integer>> list =
                new LinkedList<Map.Entry<Nature, Integer>>(map.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<Nature, Integer>>() {
            public int compare(Map.Entry<Nature, Integer> o1, Map.Entry<Nature, Integer> o2) {
                return o2.getValue() - o1.getValue();
            }
        });
        String[] originals =
                list.stream().map(l -> originalMap.get(l.getKey())).toArray(String[]::new);
        CoreDictionary.Attribute attribute = new CoreDictionary.Attribute(
                list.stream().map(i -> i.getKey()).collect(Collectors.toList())
                        .toArray(new Nature[0]),
                list.stream().map(i -> i.getValue()).mapToInt(Integer::intValue).toArray(),
                originals, list.stream().map(i -> i.getValue()).findFirst().get());
        return attribute;
    }
}
