package dev.langchain4j.store.embedding;

import lombok.Data;

import java.util.List;

@Data
public class RetrieveQueryResult {
    // 这个query是检索的文本(输入)
    private String query;
    // 这个retrieval.query是相似度匹配后的的文本(输出)
    private List<Retrieval> retrieval;
}
