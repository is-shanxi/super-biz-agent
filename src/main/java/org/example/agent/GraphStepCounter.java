package org.example.agent;

import com.alibaba.cloud.ai.graph.GraphLifecycleListener;
import com.alibaba.cloud.ai.graph.RunnableConfig;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 统计编排图执行了多少「超级步」（每个节点执行算一步）。
 *
 * <p>为什么需要它：框架的 {@code recursionLimit} 触顶时是**静默停止**的——
 * 不抛异常、也不打日志，直接返回当前状态。只有自己数步数，
 * 才能区分「正常跑完」和「被上限砍断」，从而给出诚实的提示。
 *
 * <p>每次运行新建一个实例即可，计数天然按本次运行隔离；
 * 图内可能有并行节点，所以用 {@link AtomicInteger}。
 */
public class GraphStepCounter implements GraphLifecycleListener {

    private final AtomicInteger steps = new AtomicInteger();

    @Override
    public void before(String nodeId, Map<String, Object> state, RunnableConfig config, Long duration) {
        steps.incrementAndGet();
    }

    /** 已执行的步数。 */
    public int stepCount() {
        return steps.get();
    }
}
