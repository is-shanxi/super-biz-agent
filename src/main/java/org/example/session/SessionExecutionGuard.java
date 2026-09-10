package org.example.session;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话执行守卫：保证同一会话的请求串行执行，不同会话仍可并行。
 *
 * <p>用法：开始处理前 {@link #tryAcquire(String)}，处理结束（务必在 finally 中）
 * {@link #release(String)}。tryAcquire 返回 false 表示该会话正在处理中，
 * 调用方应拒绝（或排队）本次请求，避免同一会话的“读-生成-写回”交叉导致历史乱序。
 */
public class SessionExecutionGuard {

    /** 正在处理中的会话ID集合。add 返回 false 即表示已存在，天然实现“占用”语义。 */
    private final Set<String> busySessions = ConcurrentHashMap.newKeySet();

    /** 尝试占用会话；成功返回 true，已被占用返回 false。 */
    public boolean tryAcquire(String sessionId) {
        return busySessions.add(sessionId);
    }

    /** 释放会话占用。必须在 finally 中调用，避免异常时永久占用。 */
    public void release(String sessionId) {
        busySessions.remove(sessionId);
    }

    /** 会话是否正在处理中。 */
    public boolean isBusy(String sessionId) {
        return busySessions.contains(sessionId);
    }
}
