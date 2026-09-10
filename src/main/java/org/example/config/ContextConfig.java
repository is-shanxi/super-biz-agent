package org.example.config;

import org.example.context.ContextAssembler;
import org.example.context.ContextBudget;
import org.example.context.HeuristicTokenEstimator;
import org.example.context.LongMessageTruncator;
import org.example.context.TokenEstimator;
import org.example.context.ToolSchemaCostCalculator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 上下文预算相关装配。
 *
 * <p>TokenEstimator 是可替换的：现在是本地启发式估算，
 * 以后可换成调用 DashScope tokenize 的精确实现，业务代码不用改。
 */
@Configuration
public class ContextConfig {

    @Bean
    public TokenEstimator tokenEstimator() {
        return new HeuristicTokenEstimator();
    }

    @Bean
    public ContextAssembler contextAssembler(
            TokenEstimator tokenEstimator,
            @Value("${context.per-message-overhead:4}") int perMessageOverhead) {
        return new ContextAssembler(tokenEstimator, perMessageOverhead);
    }

    @Bean
    public ToolSchemaCostCalculator toolSchemaCostCalculator(TokenEstimator tokenEstimator) {
        return new ToolSchemaCostCalculator(tokenEstimator);
    }

    @Bean
    public LongMessageTruncator longMessageTruncator(
            TokenEstimator tokenEstimator,
            @Value("${context.max-single-message-tokens:4000}") int maxSingleMessageTokens) {
        return new LongMessageTruncator(tokenEstimator, maxSingleMessageTokens);
    }

    @Bean
    public ContextBudget contextBudget(
            @Value("${context.max-input-tokens:8000}") int maxInputTokens,
            @Value("${context.reserve-output-tokens:2000}") int reserveOutputTokens,
            @Value("${context.safety-margin-ratio:0.85}") double safetyMarginRatio) {
        return new ContextBudget(maxInputTokens, reserveOutputTokens, safetyMarginRatio);
    }
}
