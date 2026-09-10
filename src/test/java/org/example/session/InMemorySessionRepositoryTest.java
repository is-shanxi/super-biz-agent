package org.example.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 内存版会话存储的单元测试（纯 Java，不依赖 Spring/Redis/MySQL）。
 */
class InMemorySessionRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(30);
    private static final int CAPACITY = 100;
    private static final int MAX_TURNS = 6;

    private InMemorySessionRepository newRepo(MutableClock clock) {
        return new InMemorySessionRepository(clock, TTL, CAPACITY);
    }

    @Test
    @DisplayName("保存后能用ID查到会话")
    void savesAndFindsSession() {
        MutableClock clock = new MutableClock(T0);
        InMemorySessionRepository repo = newRepo(clock);

        Session session = new Session("s1", clock.instant(), MAX_TURNS);
        repo.save(session);

        assertTrue(repo.find("s1").isPresent(), "保存后的会话应能查到");
        assertSame(session, repo.find("s1").get(), "应返回同一个会话对象");
    }

    @Test
    @DisplayName("查不存在的会话返回空")
    void returnsEmptyWhenMissing() {
        InMemorySessionRepository repo = newRepo(new MutableClock(T0));

        assertTrue(repo.find("nope").isEmpty());
    }

    @Test
    @DisplayName("空闲超过TTL的会话会被清理，查不到")
    void evictsIdleSessionAfterTtl() {
        MutableClock clock = new MutableClock(T0);
        InMemorySessionRepository repo = newRepo(clock);

        repo.save(new Session("s1", clock.instant(), MAX_TURNS));
        assertTrue(repo.find("s1").isPresent(), "刚保存时应能查到");

        // 快进 31 分钟，期间没有任何访问
        clock.advance(Duration.ofMinutes(31));

        assertTrue(repo.find("s1").isEmpty(), "空闲超过TTL后应被清理");
    }

    @Test
    @DisplayName("删除后查不到")
    void deletesSession() {
        MutableClock clock = new MutableClock(T0);
        InMemorySessionRepository repo = newRepo(clock);
        repo.save(new Session("s1", clock.instant(), MAX_TURNS));

        repo.delete("s1");

        assertTrue(repo.find("s1").isEmpty());
    }

    @Test
    @DisplayName("超过容量上限时，淘汰最久未访问的会话")
    void evictsLeastRecentlyUsedWhenOverCapacity() {
        MutableClock clock = new MutableClock(T0);
        InMemorySessionRepository repo = new InMemorySessionRepository(clock, TTL, 2);

        repo.save(new Session("s1", clock.instant(), MAX_TURNS)); // T0
        clock.advance(Duration.ofMinutes(1));
        repo.save(new Session("s2", clock.instant(), MAX_TURNS)); // T0+1
        clock.advance(Duration.ofMinutes(1));
        repo.save(new Session("s3", clock.instant(), MAX_TURNS)); // T0+2：超过容量2，应淘汰最旧的 s1

        assertTrue(repo.find("s1").isEmpty(), "最久未访问的 s1 应被淘汰");
        assertTrue(repo.find("s2").isPresent(), "较新的 s2 应保留");
        assertTrue(repo.find("s3").isPresent(), "最新的 s3 应保留");
    }
}
