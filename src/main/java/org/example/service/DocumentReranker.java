package org.example.service;

import java.util.List;

/**
 * 文档重排器接口
 * 对初召回结果做查询相关的二次排序（cross-encoder），返回按相关性降序的候选列表。
 * 后续可替换为本地 cross-encoder 或启发式实现而不改动调用方。
 */
public interface DocumentReranker {

    /**
     * 对候选文档按与 query 的相关性重新排序（降序，最相关在前）
     *
     * @param query      用户查询（重排用原始 query）
     * @param candidates 初召回候选（来自向量检索），顺序无关
     * @return 重排后的候选列表（元素与入参同一批对象，仅顺序变化）；异常时抛出由调用方决定重试/降级
     */
    List<VectorSearchService.SearchResult> rerank(String query, List<VectorSearchService.SearchResult> candidates);
}
