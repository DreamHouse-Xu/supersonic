package com.tencent.supersonic.chat.server.pojo;

import com.tencent.supersonic.chat.api.pojo.request.ChatParseReq;
import com.tencent.supersonic.chat.api.pojo.response.ChatParseResp;
import com.tencent.supersonic.chat.server.agent.Agent;
import lombok.Data;

import java.util.Objects;

@Data
public class ParseContext {
    private ChatParseReq request;
    private ChatParseResp response;
    private Agent agent;

    public ParseContext(ChatParseReq request, ChatParseResp response) {
        this.request = request;
        this.response = response;
    }

    public boolean enableNL2SQL() {
        return Objects.nonNull(agent) && agent.containsDatasetTool();
    }

    public boolean enableLLM() {
        return !request.isDisableLLM();
    }

    /**
     * 这个方法判断是否需要向用户展示选项并收集其选择偏好
         * 当系统提供多个解析选项但用户还未选择时，需要向用户收集反馈
         * 通过反馈了解用户的真实意图，以便优化后续的解析准确性
         * 这通常用于大模型解析场景，当模型无法确定唯一正确答案时，需要人工介入确认
     * @return
     */
    public boolean needFeedback() {
        return agent.enableFeedback()
                //用户尚未选择特定的解析结果 && 系统返回了多个可选的解析结果
                && (Objects.isNull(request.getSelectedParse())  && response.getSelectedParses().size() > 1);
    }

    /**
     * 当用户选择了某个解析结果时，可能需要进一步使用LLM进行优化或生成SQL
     * 当系统已有候选解析结果时，可以利用LLM进行后续处理
     * 确保在有解析需求且LLM可用的情况下才启用大模型解析流程
     * @return
     */
    public boolean needLLMParse() {
        return enableLLM()
                //用户已选择特定的解析结果 ||  系统已生成了解析结果列表
                && (Objects.nonNull(request.getSelectedParse()) || !response.getSelectedParses().isEmpty());
    }
}
