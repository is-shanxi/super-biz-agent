package org.example.session;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

/**
 * 基于 Redis 的会话缓存（Cache-Aside 的缓存侧）。
 *
 * key 形如 {@code chat:session:<id>}，value 为 JSON，带 TTL 自动过期。
 */
public class RedisSessionCache implements SessionCache {

    private static final String KEY_PREFIX = "chat:session:";

    private final StringRedisTemplate redis;
    private final SessionCodec codec;
    private final Duration ttl;
    private final int maxTurns;

    public RedisSessionCache(StringRedisTemplate redis, SessionCodec codec, Duration ttl, int maxTurns) {
        this.redis = redis;
        this.codec = codec;
        this.ttl = ttl;
        this.maxTurns = maxTurns;
    }

    @Override
    public Optional<Session> get(String id) {
        String json = redis.opsForValue().get(KEY_PREFIX + id);
        if (json == null) {
            return Optional.empty();
        }
        return Optional.of(codec.decode(json, maxTurns));
    }

    @Override
    public void put(Session session) {
        redis.opsForValue().set(KEY_PREFIX + session.id(), codec.encode(session), ttl);
    }

    @Override
    public void evict(String id) {
        redis.delete(KEY_PREFIX + id);
    }
}
