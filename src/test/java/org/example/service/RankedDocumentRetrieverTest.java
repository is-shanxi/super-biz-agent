package org.example.service;

import org.example.config.RagRerankProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RankedDocumentRetriever 接线单测：覆盖截断/纯向量开关/重试成功/双败降级/候选不足跳过重排。
 */
class RankedDocumentRetrieverTest {

    private VectorSearchService vectorSearchService;
    private DocumentReranker reranker;
    private RagRerankProperties properties;

    private static final int BASE_SIZE = 5;

    @BeforeEach
    void setUp() {
        vectorSearchService = mock(VectorSearchService.class);
        reranker = mock(DocumentReranker.class);
        properties = new RagRerankProperties();
        properties.setCandidates(BASE_SIZE);
        // 模拟真实向量检索按 k 截断
        when(vectorSearchService.searchSimilarDocuments(anyString(), anyInt()))
                .thenAnswer(inv -> recallAll().subList(0,
                        Math.min((Integer) inv.getArgument(1), BASE_SIZE)));
    }

    private RankedDocumentRetriever retriever(int ragTopK) {
        return new RankedDocumentRetriever(vectorSearchService, reranker, properties, ragTopK);
    }

    private List<VectorSearchService.SearchResult> recallAll() {
        List<VectorSearchService.SearchResult> list = new ArrayList<>();
        for (String id : List.of("A", "B", "C", "D", "E")) {
            list.add(result(id));
        }
        return list;
    }

    private VectorSearchService.SearchResult result(String id) {
        VectorSearchService.SearchResult r = new VectorSearchService.SearchResult();
        r.setId(id);
        r.setContent(id);
        r.setScore(1.0f);
        return r;
    }

    private List<String> ids(List<VectorSearchService.SearchResult> list) {
        return list.stream().map(VectorSearchService.SearchResult::getId).collect(Collectors.toList());
    }

    @Test
    void rerankReordersAndTruncatesToTopK() {
        properties.setEnabled(true);
        List<VectorSearchService.SearchResult> reversed = new ArrayList<>(recallAll());
        Collections.reverse(reversed); // E D C B A
        when(reranker.rerank(anyString(), org.mockito.ArgumentMatchers.anyList())).thenReturn(reversed);

        List<VectorSearchService.SearchResult> out = retriever(2).search("q");
        assertEquals(List.of("E", "D"), ids(out)); // 重排后截断取 rag.top-k=2
    }

    @Test
    void disabledUsesPureVectorRecall() {
        properties.setEnabled(false);
        List<VectorSearchService.SearchResult> out = retriever(2).search("q");
        assertEquals(List.of("A", "B"), ids(out)); // 按 rag.top-k=2 纯向量召回
        verify(reranker, never()).rerank(anyString(), org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void rerankFailsThenRetrySucceeds() {
        properties.setEnabled(true);
        List<VectorSearchService.SearchResult> reversed = new ArrayList<>(recallAll());
        Collections.reverse(reversed); // E D C B A
        when(reranker.rerank(anyString(), org.mockito.ArgumentMatchers.anyList()))
                .thenThrow(new RuntimeException("network glitch"))
                .thenReturn(reversed);

        List<VectorSearchService.SearchResult> out = retriever(2).search("q");
        assertEquals(List.of("E", "D"), ids(out)); // 重试成功后按重排顺序截断
    }

    @Test
    void rerankFailsTwiceFallsBackToRecallOrder() {
        properties.setEnabled(true);
        when(reranker.rerank(anyString(), org.mockito.ArgumentMatchers.anyList()))
                .thenThrow(new RuntimeException("still failing"));

        List<VectorSearchService.SearchResult> out = retriever(2).search("q");
        assertEquals(List.of("A", "B"), ids(out)); // 降级：初召顺序前 rag.top-k 条
    }

    @Test
    void noRerankWhenCandidatesNotMoreThanTopK() {
        properties.setEnabled(true);
        List<VectorSearchService.SearchResult> out = retriever(BASE_SIZE).search("q");
        assertEquals(List.of("A", "B", "C", "D", "E"), ids(out)); // 候选不足 top-k，直接返回
        verify(reranker, never()).rerank(anyString(), org.mockito.ArgumentMatchers.anyList());
    }
}
