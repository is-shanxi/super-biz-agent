package org.example.session;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版会话存储（空壳，等待测试驱动实现）。
 *
 * 注意：暂时没有任何真实逻辑，只为让测试能编译并“正确地失败”。
 */
public class InMemorySessionRepository implements SessionRepository {

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration idleTtl;
    private final int maxSessions;

    public InMemorySessionRepository(Clock clock, Duration idleTtl, int maxSessions) {
        this.clock = clock;
        this.idleTtl = idleTtl;
        this.maxSessions = maxSessions;
    }

    @Override
    public Optional<Session> find(String id) {
        evictIdleSessions();
        Session session = sessions.get(id);
        if (session == null) {
            return Optional.empty();
        }
        // 读到即视为一次访问，刷新时间（对应 Redis 的续期、MySQL 的 last_active_at）
        session.touch(clock.instant());
        return Optional.of(session);
    }

    @Override
    public void save(Session session) {
        sessions.put(session.id(), session);
        evictOverCapacity();
    }

    @Override
    public void delete(String id) {
        sessions.remove(id);
    }

    /** 超过容量上限时，淘汰最久未访问（LRU）的会话，直到回到上限内。 */
    private void evictOverCapacity() {
        while (sessions.size() > maxSessions) {
            Session leastRecentlyUsed = null;
            for (Session candidate : sessions.values()) {
                if (leastRecentlyUsed == null
                        || candidate.lastAccessAt().isBefore(leastRecentlyUsed.lastAccessAt())) {
                    leastRecentlyUsed = candidate;
                }
            }
            if (leastRecentlyUsed == null) {
                return;
            }
            sessions.remove(leastRecentlyUsed.id());
        }
    }

    /** 惰性清理：每次访问时顺手清理空闲超过 TTL 的会话。 */
    private void evictIdleSessions() {
        Instant deadline = clock.instant().minus(idleTtl);
        sessions.values().removeIf(session -> session.lastAccessAt().isBefore(deadline));
    }
}
