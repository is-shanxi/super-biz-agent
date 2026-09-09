package org.example.config;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.rerank.DashScopeRerankModel;
import com.alibaba.cloud.ai.dashscope.rerank.DashScopeRerankOptions;
import okhttp3.OkHttpClient;
import org.example.service.DashScopeDocumentReranker;
import org.example.service.DocumentReranker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.OkHttp3ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Rerank 装配配置
 * 显式手工构建 DashScopeRerankModel（默认模型显式写 gte-rerank-v2，避免 spring-ai-alibaba RC2
 * 自动装配默认使用已下线的 gte-rerank 模型），并以薄接口 DocumentReranker 暴露，便于后续替换实现。
 */
@Configuration
public class RerankConfig {

    /**
     * 组装 DocumentReranker Bean（仅 rag.rerank.enabled=true 时创建）
     */
    @Bean
    @ConditionalOnProperty(prefix = "rag.rerank", name = "enabled", havingValue = "true", matchIfMissing = true)
    public DocumentReranker documentReranker(RagRerankProperties properties,
                                             @Value("${spring.ai.dashscope.api-key}") String apiKey) {
        // 独立的 HTTP 客户端（重排用自身的超时），避免污染全局 RestClient.Builder Bean
        OkHttpClient httpClient = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofMillis(properties.getTimeout()))
                .readTimeout(Duration.ofMillis(properties.getTimeout()))
                .writeTimeout(Duration.ofMillis(properties.getTimeout()))
                .callTimeout(Duration.ofMillis(properties.getTimeout()))
                .build();

        DashScopeApi dashScopeApi = DashScopeApi.builder()
                .apiKey(apiKey)
                .restClientBuilder(RestClient.builder()
                        .requestFactory(new OkHttp3ClientHttpRequestFactory(httpClient)))
                .build();

        DashScopeRerankOptions options = DashScopeRerankOptions.builder()
                .withModel(properties.getModel())
                .withReturnDocuments(true)
                .build();

        DashScopeRerankModel rerankModel = new DashScopeRerankModel(dashScopeApi, options);
        return new DashScopeDocumentReranker(rerankModel, properties);
    }
}
