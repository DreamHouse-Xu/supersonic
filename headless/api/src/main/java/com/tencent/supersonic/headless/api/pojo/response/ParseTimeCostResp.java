package com.tencent.supersonic.headless.api.pojo.response;

import lombok.Data;

import java.io.Serializable;

@Data
public class ParseTimeCostResp implements Serializable {

    private long parseStartTime;
    private long parseTime; // 整个解析耗时
    private long sqlTime; // 生成物理sql的耗时

    public ParseTimeCostResp() {
        this.parseStartTime = System.currentTimeMillis();
    }
}
