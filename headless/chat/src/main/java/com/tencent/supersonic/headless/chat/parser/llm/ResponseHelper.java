package com.tencent.supersonic.headless.chat.parser.llm;

import com.tencent.supersonic.common.pojo.Text2SQLExemplar;
import com.tencent.supersonic.headless.chat.query.llm.s2sql.LLMSqlResp;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
public class ResponseHelper {

    public static String getSql(String sqlOutput) {
        String sql = "";
        try {
            sqlOutput = sqlOutput.trim();
            String pattern = "SQL:(.*)";
            Pattern regexPattern = Pattern.compile(pattern);
            Matcher matcher = regexPattern.matcher(sqlOutput);
            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (Exception e) {
            log.error("", e);
        }
        return sql;
    }

    public static Pair<String, Map<String, Double>> selfConsistencyVote(List<String> outputList) {
        //统计频次
        //遍历所有输入的字符串列表 outputList
        //使用 inputCounts Map统计每个唯一字符串出现的次数
        Map<String, Integer> inputCounts = new HashMap<>();
        for (String input : outputList) {
            inputCounts.put(input, inputCounts.getOrDefault(input, 0) + 1);
        }

        String inputMax = null;
        int maxCount = 0;
        int inputSize = outputList.size();
        Map<String, Double> votePercentage = new HashMap<>();
        for (Map.Entry<String, Integer> entry : inputCounts.entrySet()) {
            String input = entry.getKey();
            int count = entry.getValue();
            if (count > maxCount) {
                inputMax = input;
                maxCount = count;
            }
            //计算每个唯一字符串的出现比例 votePercentage
            double percentage = (double) count / inputSize;
            votePercentage.put(input, percentage);
        }
        //左值：得票最多的字符串（最高频次的SQL）、右值：Map类型，包含每个唯一字符串及其得票比例
        return Pair.of(inputMax, votePercentage);
    }

    public static Map<String, LLMSqlResp> buildSqlRespMap(List<Text2SQLExemplar> sqlExamples,
            Map<String, Double> sqlMap) {
        if (sqlMap == null) {
            return new HashMap<>();
        }
        return sqlMap.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> LLMSqlResp.builder()
                        .sqlWeight(entry.getValue()).fewShots(sqlExamples).build()));
    }
}
