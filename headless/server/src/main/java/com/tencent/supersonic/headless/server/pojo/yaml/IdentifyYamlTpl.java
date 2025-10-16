package com.tencent.supersonic.headless.server.pojo.yaml;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 数据模型详情中的identifiers
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class IdentifyYamlTpl {
    //对应bizName
    private String name;

    /** 主键 primary 外键 foreign */
    private String type;
}
