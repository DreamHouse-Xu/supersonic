package com.tencent.supersonic.headless.api.pojo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DimValueMap {

    /** dimension value in db  例如:数据库中的 对应的值为'周杰伦' */
    private String techName;

    /** dimension value for result show */
    private String bizName;

    /** dimension value for user query
     * 例如: '杰伦','Jack' 这两个在查询sql的时候,如果出现在条件的具体值中,则可以替换成'周杰伦'
     * */
    private List<String> alias = new ArrayList<>();

    private String value;
}
