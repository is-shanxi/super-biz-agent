package org.example.context;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * 估算工具定义占用的 token。
 *
 * <p>工具会以 name + description + inputSchema 的形式随每次请求发给模型，
 * 这是一块固定的 prompt 开销。之前预算里完全没算，会导致真实请求比预算更大。
 *
 * <p>只做估算，不追求精确：格式与各家模型的 chat template 并不完全一致，
 * 误差由 {@link ContextBudget} 的安全余量兜底。
 */
public class ToolSchemaCostCalculator {

    private final TokenEstimator estimator;

    public ToolSchemaCostCalculator(TokenEstimator estimator) {
        this.estimator = estimator;
    }

    /**
     * @param callbacks 本次请求会注册的全部工具；可为 null
     * @return 所有工具定义合计的估算 token 数
     */
    public int totalCost(ToolCallback[] callbacks) {
        if (callbacks == null || callbacks.length == 0) {
            return 0;
        }
        int total = 0;
        for (ToolCallback callback : callbacks) {
            ToolDefinition definition = callback.getToolDefinition();
            total += estimator.estimate(definition.name());
            total += estimator.estimate(definition.description());
            total += estimator.estimate(definition.inputSchema());
        }
        return total;
    }
}
