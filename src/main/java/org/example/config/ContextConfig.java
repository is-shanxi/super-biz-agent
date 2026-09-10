package org.example.config;

import org.example.context.ContextAssembler;
import org.example.context.HeuristicTokenEstimator;
import org.example.context.TokenEstimator;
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
}
