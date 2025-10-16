package dev.langchain4j.inmemory.spring;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmbeddingStoreProperties {
    //默认不持久化，如需持久化请填写持久化路径,见 EmbeddingStoreConfig 由 EmbeddingStoreParameterConfig构建
    private String persistPath;
}
