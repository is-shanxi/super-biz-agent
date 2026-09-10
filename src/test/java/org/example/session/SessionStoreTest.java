package org.example.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionStore 业务层测试。
 * 存储相关行为（TTL、删除）见 InMemorySessionRepositoryTest。
 */
class SessionStoreTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");

    private SessionStore newStore() {
        MutableClock clock = new MutableClock(T0);
        return new SessionStore(new InMemorySessionRepository(clock, Duration.ofMinutes(30), 100), clock, 6);
    }

    @Test
    @DisplayName("请求不带会话ID时自动生成ID，且用该ID能取回同一个会话")
    void generatesIdAndReusesSession() {
        SessionStore store = newStore();

        // 模拟客户端没传 Id 的请求
        Session first = store.getOrCreate(null);

        assertNotNull(first.id(), "自动生成的会话ID不应为 null（修掉旧代码不回传ID的bug）");
        assertFalse(first.id().isBlank(), "自动生成的会话ID不应为空白");

        // 用生成出来的 ID 再请求一次，应该拿到同一个会话（历史才留得住）
        Session again = store.getOrCreate(first.id());
        assertSame(first, again, "相同ID应取回同一个会话对象");
    }

    @Test
    @DisplayName("带已存在的会话ID时，返回已保存的会话而不是新建")
    void reusesExistingSession() {
        SessionStore store = newStore();

        Session first = store.getOrCreate("s1");
        Session again = store.getOrCreate("s1");

        assertSame(first, again, "相同ID应取回同一个会话对象");
    }

    @Test
    @DisplayName("appendTurn 追加一轮对话并保存到存储")
    void appendTurnPersistsHistory() {
        MutableClock clock = new MutableClock(T0);
        SessionStore store = new SessionStore(
                new InMemorySessionRepository(clock, Duration.ofMinutes(30), 100), clock, 6);

        Session session = store.getOrCreate("s1");
        store.appendTurn(session, "你好", "你好呀");

        Session reloaded = store.getOrCreate("s1");
        assertEquals(2, reloaded.messages().size(), "一轮对话应有2条消息");
        assertEquals("你好", reloaded.messages().get(0).content());
        assertEquals("你好呀", reloaded.messages().get(1).content());
    }

    @Test
    @DisplayName("clear 清空指定会话历史；不存在的会话返回 false")
    void clearRemovesHistory() {
        MutableClock clock = new MutableClock(T0);
        SessionStore store = new SessionStore(
                new InMemorySessionRepository(clock, Duration.ofMinutes(30), 100), clock, 6);

        Session session = store.getOrCreate("s1");
        store.appendTurn(session, "q", "a");

        assertTrue(store.clear("s1"), "存在的会话应清空成功");
        assertTrue(store.getOrCreate("s1").messages().isEmpty(), "清空后不应有历史");

        assertFalse(store.clear("nope"), "不存在的会话返回 false");
    }

    @Test
    @DisplayName("find 只查不建：不存在返回空，存在返回同一会话")
    void findDoesNotCreate() {
        MutableClock clock = new MutableClock(T0);
        SessionStore store = new SessionStore(
                new InMemorySessionRepository(clock, Duration.ofMinutes(30), 100), clock, 6);

        assertTrue(store.find("nope").isEmpty(), "不存在的会话应返回空，而不是顺手创建");

        Session session = store.getOrCreate("s1");
        assertTrue(store.find("s1").isPresent());
        assertSame(session, store.find("s1").get());
    }
}
