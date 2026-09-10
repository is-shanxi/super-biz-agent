package org.example.session;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cache-Aside 组合逻辑测试：用内存版权威存储 + 内存版假缓存，不依赖 Redis/MySQL。
 */
class CachedSessionRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");

    private InMemorySessionRepository store;
    private InMemorySessionCache cache;
    private CachedSessionRepository repository;

    @BeforeEach
    void setUp() {
        MutableClock clock = new MutableClock(T0);
        store = new InMemorySessionRepository(clock, Duration.ofMinutes(30), 100);
        cache = new InMemorySessionCache();
        repository = new CachedSessionRepository(store, cache);
    }

    @Test
    @DisplayName("缓存未命中时回源权威存储，并写入缓存")
    void missLoadsFromStoreAndCaches() {
        store.save(new Session("s1", T0, 6));

        assertTrue(repository.find("s1").isPresent(), "应回源查到会话");
        assertTrue(cache.contains("s1"), "回源后应写入缓存，下次可直接命中");
    }

    @Test
    @DisplayName("缓存命中时直接返回缓存内容（存储为空也能返回）")
    void hitReturnsFromCache() {
        Session session = new Session("s1", T0, 6);
        session.addTurn("q", "a");
        cache.put(session); // 只放缓存，权威存储里没有

        Session found = repository.find("s1").orElseThrow();
        assertEquals("q", found.messages().get(0).content());
    }

    @Test
    @DisplayName("保存时同时写权威存储和缓存")
    void saveWritesStoreAndCache() {
        repository.save(new Session("s1", T0, 6));

        assertTrue(store.find("s1").isPresent(), "应写入权威存储");
        assertTrue(cache.contains("s1"), "应更新缓存");
    }

    @Test
    @DisplayName("删除时同时删权威存储和缓存")
    void deleteRemovesStoreAndCache() {
        Session session = new Session("s1", T0, 6);
        store.save(session);
        cache.put(session);

        repository.delete("s1");

        assertTrue(store.find("s1").isEmpty(), "权威存储应删除");
        assertFalse(cache.contains("s1"), "缓存应失效");
    }

    @Test
    @DisplayName("两边都没有时返回空")
    void returnsEmptyWhenNowhere() {
        assertTrue(repository.find("nope").isEmpty());
    }
}
