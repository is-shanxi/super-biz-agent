package org.example.agent;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.hook.ModelHook;
import org.springframework.ai.chat.messages.AssistantMessage;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 统计单个子 Agent 单次运行实际用了几次模型调用、几次工具调用。
 *
 * <p>为什么要它：{@code aiops.guardrail.*} 的限额必须按实际用量来定，
 * 而框架把限额计数藏在内部的 {@code RunnableConfig.context()} 里（私有键名）。
 * 这里自己用公开 API 数一份，既能量出真实用量，又便于将来场景变化后重新校准。
 *
 * <p>继承 {@link ModelHook} 会自动注册在 BEFORE_MODEL / AFTER_MODEL 两个位置，
 * 并省掉 {@code setAgent/getAgent} 等样板方法。
 *
 * <p>每个子 Agent 应各持一个实例，口径才与 {@code runLimit}（每次运行）一致。
 */
public class GuardrailUsageHook extends ModelHook {

    private final String name;
    private final AtomicInteger modelCalls = new AtomicInteger();
    private final AtomicInteger toolCalls = new AtomicInteger();

    public GuardrailUsageHook(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public CompletableFuture<Map<String, Object>> beforeModel(OverAllState state, RunnableConfig config) {
        modelCalls.incrementAndGet();
        return CompletableFuture.completedFuture(Map.of());
    }

    @Override
    public CompletableFuture<Map<String, Object>> afterModel(OverAllState state, RunnableConfig config) {
        toolCalls.addAndGet(countToolCalls(state));
        return CompletableFuture.completedFuture(Map.of());
    }

    /**
     * 数最后一条 AssistantMessage 请求了几个工具调用。
     *
     * <p>做法与框架自身的 ToolCallLimitHook 一致：从 state 的 messages 取最后一条。
     */
    static int countToolCalls(OverAllState state) {
        if (state == null) {
            return 0;
        }
        Object raw = state.value("messages").orElse(null);
        if (!(raw instanceof List<?> messages) || messages.isEmpty()) {
            return 0;
        }
        Object last = messages.get(messages.size() - 1);
        return last instanceof AssistantMessage assistant ? assistant.getToolCalls().size() : 0;
    }

    /** 已发生的模型调用次数。 */
    public int modelCalls() {
        return modelCalls.get();
    }

    /** 已请求的工具调用次数。 */
    public int toolCalls() {
        return toolCalls.get();
    }
}
