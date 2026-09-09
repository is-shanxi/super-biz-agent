package org.example.service;

import org.example.config.RagRerankProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 召回 + 重排 的组合检索器。
 * <p>流程：向量召回 rerank.candidates 条 → cross-encoder 重排 → 截断取 rag.top-k 条。
 * <p>关闭重排（rag.rerank.enabled=false）时退化为纯向量检索（等价于直接调 VectorSearchService）。
 * <p>重排失败先重试 1 次，仍失败则降级返回初召顺序，保证 Agent 检索不断链。
 */
@Service
public class RankedDocumentRetriever {

    private static final Logger logger = LoggerFactory.getLogger(RankedDocumentRetriever.class);

    private final VectorSearchService vectorSearchService;
    private final DocumentReranker reranker;
    private final RagRerankProperties properties;
    private final int ragTopK;

    @Autowired
    public RankedDocumentRetriever(VectorSearchService vectorSearchService,
                                   DocumentReranker reranker,
                                   RagRerankProperties properties,
                                   @Value("${rag.top-k:3}") int ragTopK) {
        this.vectorSearchService = vectorSearchService;
        this.reranker = reranker;
        this.properties = properties;
        this.ragTopK = ragTopK;
    }

    /**
     * 执行召回 + 重排，返回最终交付给模型的 top-k 条
     */
    public List<VectorSearchService.SearchResult> search(String query) {
        // 关闭重排 / 无重排器可用时：直接走纯向量检索
        if (!properties.isEnabled() || reranker == null) {
            return vectorSearchService.searchSimilarDocuments(query, ragTopK);
        }

        int candidates = Math.max(properties.getCandidates(), ragTopK);
        List<VectorSearchService.SearchResult> recalled = vectorSearchService.searchSimilarDocuments(query, candidates);
        if (recalled == null || recalled.isEmpty()) {
            return recalled;
        }
        // 候选不足 rag.top-k 时无需重排
        if (recalled.size() <= ragTopK) {
            return recalled;
        }

        try {
            return truncate(reranker.rerank(query, recalled));
        } catch (Exception first) {
            logger.warn("RAG 重排失败，重试一次: {}", first.getMessage());
            try {
                return truncate(reranker.rerank(query, recalled));
            } catch (Exception second) {
                // 重排持续失败：降级返回初召顺序，不让检索/Agent 断链
                logger.error("RAG 重排重试仍失败，降级为纯向量召回结果: {}", second.getMessage(), second);
                return recalled.subList(0, Math.min(ragTopK, recalled.size()));
            }
        }
    }

    private List<VectorSearchService.SearchResult> truncate(List<VectorSearchService.SearchResult> ranked) {
        if (ranked == null || ranked.isEmpty()) {
            return ranked;
        }
        return new ArrayList<>(ranked.subList(0, Math.min(ragTopK, ranked.size())));
    }
}
