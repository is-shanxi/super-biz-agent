package org.example.service;

import com.alibaba.cloud.ai.dashscope.rerank.DashScopeRerankModel;
import com.alibaba.cloud.ai.dashscope.rerank.DashScopeRerankOptions;
import com.alibaba.cloud.ai.document.DocumentWithScore;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.example.config.RagRerankProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DashScope 文本重排实现（默认模型 gte-rerank-v2）
 * 通过 spring-ai-alibaba 的 RerankModel 对初召回结果打分重排。
 */
public class DashScopeDocumentReranker implements DocumentReranker {

    private static final Logger logger = LoggerFactory.getLogger(DashScopeDocumentReranker.class);

    /** 注入 Document 元数据里的候选下标，用于把重排结果无歧义映射回原候选 */
    private static final String RERANK_IDX_KEY = "_rerank_idx";

    private final DashScopeRerankModel rerankModel;
    private final RagRerankProperties properties;

    public DashScopeDocumentReranker(DashScopeRerankModel rerankModel, RagRerankProperties properties) {
        this.rerankModel = rerankModel;
        this.properties = properties;
    }

    @Override
    public List<VectorSearchService.SearchResult> rerank(String query,
                                                         List<VectorSearchService.SearchResult> candidates) {
        if (query == null || query.isBlank() || candidates == null || candidates.size() < 2) {
            return candidates;
        }

        List<Document> docs = new ArrayList<>(candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            docs.add(new Document(buildRerankText(candidates.get(i)),
                    Map.of(RERANK_IDX_KEY, i)));
        }

        DashScopeRerankOptions options = DashScopeRerankOptions.builder()
                .withModel(properties.getModel())
                .withTopN(docs.size())
                .withReturnDocuments(true)
                .build();

        logger.debug("调用 DashScope rerank 模型: {}, query: {}, candidates: {}", properties.getModel(), query, docs.size());
        RerankResponse response = rerankModel.call(new RerankRequest(query, docs, options));

        List<VectorSearchService.SearchResult> reranked = new ArrayList<>(docs.size());
        Set<Integer> seen = new HashSet<>();
        if (response != null && response.getResults() != null) {
            for (DocumentWithScore scored : response.getResults()) {
                Object idxObj = scored.getOutput().getMetadata().get(RERANK_IDX_KEY);
                if (!(idxObj instanceof Number number)) {
                    continue;
                }
                int idx = number.intValue();
                if (idx < 0 || idx >= candidates.size() || !seen.add(idx)) {
                    continue;
                }
                reranked.add(candidates.get(idx));
                logger.debug("rerank #{}: score={}, source={}", reranked.size(), scored.getScore(), idx);
            }
        }

        // 若 API 返回数少于候选（异常/截断），把未出现的候选按原顺序补齐，保证结果完整
        for (int i = 0; i < candidates.size() && reranked.size() < candidates.size(); i++) {
            if (seen.add(i)) {
                reranked.add(candidates.get(i));
            }
        }
        return reranked;
    }

    /**
     * 组装送重排的文本：默认纯 chunk content；开启 include-source-prefix 时前置 [来源文件名]
     */
    private String buildRerankText(VectorSearchService.SearchResult result) {
        if (!properties.isIncludeSourcePrefix() || result.getMetadata() == null || result.getMetadata().isBlank()) {
            return result.getContent();
        }
        try {
            JsonObject metadata = JsonParser.parseString(result.getMetadata()).getAsJsonObject();
            String fileName = metadata.has("_file_name") && !metadata.get("_file_name").isJsonNull()
                    ? metadata.get("_file_name").getAsString() : null;
            return fileName == null || fileName.isBlank()
                    ? result.getContent()
                    : "[" + fileName + "]\n" + result.getContent();
        } catch (Exception e) {
            logger.warn("解析重排来源前缀失败，回退为纯内容: {}", e.getMessage());
            return result.getContent();
        }
    }
}
