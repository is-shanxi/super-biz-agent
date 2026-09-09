package org.example.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 召回后重排（Rerank）配置
 */
@Configuration
@ConfigurationProperties(prefix = "rag.rerank")
public class RagRerankProperties {

    /** 是否启用重排；false = 回到纯向量检索（A/B、回归对比用） */
    private boolean enabled = true;

    /** 初召回条数（向量召回这么多条再交给重排） */
    private int candidates = 10;

    /** DashScope 文本重排模型（基础版 gte-rerank 已下线，默认使用 gte-rerank-v2） */
    private String model = "gte-rerank-v2";

    /** 单次重排 HTTP 超时（毫秒） */
    private long timeout = 10000L;

    /** 是否在重排文本前加 [来源文件名] 前缀（默认关闭，保持与索引文本一致） */
    private boolean includeSourcePrefix = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getCandidates() {
        return candidates;
    }

    public void setCandidates(int candidates) {
        this.candidates = candidates;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public long getTimeout() {
        return timeout;
    }

    public void setTimeout(long timeout) {
        this.timeout = timeout;
    }

    public boolean isIncludeSourcePrefix() {
        return includeSourcePrefix;
    }

    public void setIncludeSourcePrefix(boolean includeSourcePrefix) {
        this.includeSourcePrefix = includeSourcePrefix;
    }
}
