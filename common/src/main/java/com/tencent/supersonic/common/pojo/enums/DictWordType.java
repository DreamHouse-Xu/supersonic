package com.tencent.supersonic.common.pojo.enums;

import org.apache.commons.lang3.StringUtils;

import java.util.Objects;

/** * nature type such as : metric、dimension etc. */
public enum DictWordType {
    METRIC("metric"),

    DIMENSION("dimension"),

    VALUE("value"),

    DATASET("dataSet"),

    NUMBER("m"),

    TAG("tag"),

    TERM("term"),

    SUFFIX("suffix");

    public static final String NATURE_SPILT = "_";
    public static final String SPACE = " ";
    private String type;

    DictWordType(String type) {
        this.type = type;
    }

    public String getType() {
        return NATURE_SPILT + type;
    }

    /**
     * 根据输入的nature字符串解析出对应的词性类型
     *
     * @param nature 输入的nature字符串，应以"_"开头
     * @return 返回匹配的DictWordType枚举值，如果无法匹配则返回null
     *
     *         解析规则： 1. 如果nature以枚举类型的type结尾，则返回对应的枚举值 2. 如果nature分割后长度为2且第二部分是数字，则认为是DATASET类型 3.
     *         如果nature分割后长度为3且第二、三部分都是数字，则认为是VALUE类型 4. 其他情况返回null
     */
    public static DictWordType getNatureType(String nature) {
        if (StringUtils.isEmpty(nature) || !nature.startsWith(NATURE_SPILT)) {
            return null;
        }
        for (DictWordType dictWordType : values()) {
            if (nature.endsWith(dictWordType.getType())) {
                return dictWordType;
            }
        }
        // dataSet 格式为 "_数字"
        String[] natures = nature.split(DictWordType.NATURE_SPILT);
        if (natures.length == 2 && StringUtils.isNumeric(natures[1])) {
            return DATASET;
        }
        // value "_数字_数字"
        if (natures.length == 3 && StringUtils.isNumeric(natures[1])
                && StringUtils.isNumeric(natures[2])) {
            return VALUE;
        }
        return null;
    }

    public static DictWordType of(TypeEnums type) {
        for (DictWordType wordType : DictWordType.values()) {
            if (wordType.name().equalsIgnoreCase(type.name())) {
                return wordType;
            }
        }
        return null;
    }

    public static String getSuffixNature(TypeEnums type) {
        DictWordType wordType = of(type);
        if (Objects.nonNull(wordType)) {
            return wordType.type;
        }
        return "";
    }
}
