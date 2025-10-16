package com.tencent.supersonic.chat.server.plugin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PluginRecallResult {

    private ChatPlugin plugin;

    private Set<Long> dataSetIds;//插件命中的数据集id列表

    private double score;

    private double distance;//插件plugin的问题样例与查询文本的相似度
}
