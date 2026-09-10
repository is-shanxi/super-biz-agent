package org.example.session;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RedisSessionCache 集成测试：需要本机 Redis（localhost:6379）可用，否则整类跳过。
 */
class RedisSessionCacheTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");
    private static final String KEY = "chat:session:t1";

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redisTemplate;
    private static boolean available;

    private RedisSessionCache cache;

    @BeforeAll
    static void connectRedis() {
        try {
            factory = new LettuceConnectionFactory("localhost", 6379);
            String password = readDotEnv().getProperty("REDIS_PASSWORD");
            if (password != null && !password.isBlank()) {
                factory.setPassword(password);
            }
            factory.afterPropertiesSet();
            redisTemplate = new StringRedisTemplate(factory);
            redisTemplate.afterPropertiesSet();
            redisTemplate.getConnectionFactory().getConnection().ping();
            available = true;
        } catch (Exception e) {
            available = false;
        }
    }

    private static java.util.Properties readDotEnv() {
        java.util.Properties props = new java.util.Properties();
        java.nio.file.Path path = java.nio.file.Path.of(".env");
        if (!java.nio.file.Files.exists(path)) {
            return props;
        }
        try {
            for (String line : java.nio.file.Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || !trimmed.contains("=")) {
                    continue;
                }
                int idx = trimmed.indexOf('=');
                props.setProperty(trimmed.substring(0, idx).trim(), trimmed.substring(idx + 1).trim());
            }
        } catch (Exception ignored) {
            // 读不到就当作没有
        }
        return props;
    }

    @AfterAll
    static void closeRedis() {
        if (factory != null) {
            factory.destroy();
        }
    }

    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(available, "本机 Redis 不可用，跳过 Redis 集成测试");
        redisTemplate.delete(KEY);
        cache = new RedisSessionCache(redisTemplate, new SessionCodec(), Duration.ofMinutes(30), 6);
    }

    @Test
    @DisplayName("写入后能读回，且会话内容完整")
    void putThenGetRoundTrip() {
        Session session = new Session("t1", T0, 6);
        session.addTurn("你好", "你好呀");

        cache.put(session);

        Session loaded = cache.get("t1").orElseThrow();
        assertEquals("t1", loaded.id());
        assertEquals(2, loaded.messages().size());
        assertEquals("你好", loaded.messages().get(0).content());
        assertEquals("你好呀", loaded.messages().get(1).content());
    }

    @Test
    @DisplayName("缓存条目带有 TTL")
    void putSetsTtl() {
        cache.put(new Session("t1", T0, 6));

        Long expireSeconds = redisTemplate.getExpire(KEY);
        assertNotNull(expireSeconds);
        assertTrue(expireSeconds > 0, "应设置了过期时间，实际: " + expireSeconds);
    }

    @Test
    @DisplayName("淘汰后读不到")
    void evictRemovesEntry() {
        cache.put(new Session("t1", T0, 6));

        cache.evict("t1");

        assertTrue(cache.get("t1").isEmpty());
    }

    @Test
    @DisplayName("不存在的 key 返回空")
    void getMissingReturnsEmpty() {
        assertTrue(cache.get("nope").isEmpty());
    }
}
