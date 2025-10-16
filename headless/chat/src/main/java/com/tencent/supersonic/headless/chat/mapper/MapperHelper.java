package com.tencent.supersonic.headless.chat.mapper;

import com.tencent.supersonic.headless.api.pojo.response.S2Term;
import com.tencent.supersonic.headless.chat.knowledge.helper.NatureHelper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Data
@Service
@Slf4j
public class MapperHelper {

    public Integer getStepIndex(Map<Integer, Integer> regOffsetToLength, Integer index) {

        Integer subRegLength = regOffsetToLength.get(index);
        // 如果当前索引位置index对应一个词元,则跳过该词元的长度
        if (Objects.nonNull(subRegLength)) {
            index = index + subRegLength;
        } else {
            index++;
        }
        return index;
    }

    /**
     * 根据给定的索引位置，找到该位置所属的词元偏移位置
     *
     * @param termList 词元列表
     * @param index 当前索引位置
     * @return 该索引位置所属的词元偏移位置，如果未找到则返回原索引
     */
    public Integer getStepOffset(List<S2Term> termList, Integer index) {
        // 将词元列表按偏移位置升序排序，并提取偏移位置列表
        List<Integer> offsetList = termList.stream().sorted(Comparator.comparing(S2Term::getOffset))
                .map(term -> term.getOffset()).collect(Collectors.toList());
        // 遍历偏移位置列表，找到索引位置所属的区间
        for (int j = 0; j < termList.size() - 1; j++) {
            // 如果索引位置在当前偏移和下一个偏移之间，则返回当前偏移
            if (offsetList.get(j) <= index && offsetList.get(j + 1) > index) {
                return offsetList.get(j);
            }
        }
        // 如果未找到合适的区间，返回原始索引
        return index;
    }

    // 将词元列表按照词长度排序,这种写法默认是升序排列（从小到大），并收集为Map结构
    // Key: 词元在文本中的偏移位置
    // Value: 词元的长度（字符数）
    // 当偏移位置相同时，保留长度较大的值（避免覆盖）

    public Map<Integer, Integer> getRegOffsetToLength(List<S2Term> terms) {
        return terms.stream().sorted(Comparator.comparing(S2Term::length)).collect(Collectors
                .toMap(S2Term::getOffset, term -> term.word.length(), (value1, value2) -> value2));
    }

    /**
     * * exist dimension values
     *
     * @param natures
     * @return
     */
    public boolean existDimensionValues(List<String> natures) {
        for (String nature : natures) {
            if (NatureHelper.isDimensionValueDataSetId(nature)) {
                return true;
            }
        }
        return false;
    }
}
