package org.example.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 会话执行守卫测试：保证同一会话串行，不同会话并行。
 */
class SessionExecutionGuardTest {

    @Test
    @DisplayName("同一会话第二次获取会失败（已有请求在处理）")
    void rejectsConcurrentSameSession() {
        SessionExecutionGuard guard = new SessionExecutionGuard();

        assertTrue(guard.tryAcquire("s1"), "首次应获取成功");
        assertFalse(guard.tryAcquire("s1"), "同一会话已有请求在处理，应拒绝");
    }

    @Test
    @DisplayName("不同会话互不影响，可以同时处理")
    void allowsDifferentSessions() {
        SessionExecutionGuard guard = new SessionExecutionGuard();

        assertTrue(guard.tryAcquire("s1"));
        assertTrue(guard.tryAcquire("s2"), "不同会话不应被对方阻塞");
    }

    @Test
    @DisplayName("释放后可以再次获取")
    void allowsAfterRelease() {
        SessionExecutionGuard guard = new SessionExecutionGuard();

        assertTrue(guard.tryAcquire("s1"));
        guard.release("s1");

        assertTrue(guard.tryAcquire("s1"), "释放后应能重新获取");
    }
}
