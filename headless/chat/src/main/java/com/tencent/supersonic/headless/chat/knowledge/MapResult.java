package com.tencent.supersonic.headless.chat.knowledge;

import lombok.Data;
import lombok.ToString;

import java.io.Serializable;

@Data
@ToString
public abstract class MapResult implements Serializable {
    // 这个是匹配的文本(输出)
    protected String name;
    protected int offset;

    // 这个是检索的文本(输入)
    protected String detectWord;

    protected double similarity;

    public abstract String getMapKey();

    public Boolean lessSimilar(MapResult otherResult) {
        return this.getMapKey().equals(otherResult.getMapKey())
                && this.similarity < otherResult.similarity;
    }
}
