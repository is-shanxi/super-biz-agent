package org.example.config;

import org.example.session.CachedSessionRepository;
import org.example.session.InMemorySessionRepository;
import org.example.session.MysqlSessionRepository;
import org.example.session.RedisSessionCache;
import org.example.session.SessionCache;
import org.example.session.SessionCodec;
import org.example.session.SessionExecutionGuard;
import org.example.session.SessionRepository;
import org.example.session.SessionStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Duration;

/**
 * 会话模块的 Spring 装配。
 *
 * <p>结构：业务只依赖 {@link SessionRepository}。
 * <ul>
 *   <li>{@code session.store} 选择权威存储（memory / mysql）；</li>
 *   <li>{@code session.cache.enabled} 决定是否用 Redis 做 Cache-Aside 缓存；</li>
 *   <li>启用缓存时，对外注入的是带缓存的 {@link CachedSessionRepository}（@Primary）。</li>
 * </ul>
 */
@Configuration
public class SessionConfig {

    /** 时钟单独定义为 Bean，便于测试替换，也避免各处直接调用系统时间。 */
    @Bean
    public Clock sessionClock() {
        return Clock.systemUTC();
    }

    /** 纯内存存储（开发/测试用，重启即丢）。 */
    @Bean(name = "storeSessionRepository")
    @ConditionalOnProperty(name = "session.store", havingValue = "memory")
    public SessionRepository inMemorySessionRepository(
            Clock sessionClock,
            @Value("${session.idle-ttl-minutes:30}") long idleTtlMinutes,
            @Value("${session.max-sessions:10000}") int maxSessions) {
        return new InMemorySessionRepository(sessionClock, Duration.ofMinutes(idleTtlMinutes), maxSessions);
    }

    /** MySQL 权威存储（默认）。 */
    @Bean(name = "storeSessionRepository")
    @ConditionalOnProperty(name = "session.store", havingValue = "mysql", matchIfMissing = true)
    public SessionRepository mysqlSessionRepository(
            JdbcTemplate jdbcTemplate,
            Clock sessionClock,
            @Value("${session.max-turns:6}") int maxTurns) {
        return new MysqlSessionRepository(jdbcTemplate, sessionClock, maxTurns);
    }

    /** Redis 缓存（Cache-Aside 的缓存侧）。 */
    @Bean
    @ConditionalOnProperty(name = "session.cache.enabled", havingValue = "true", matchIfMissing = true)
    public SessionCache sessionCache(
            StringRedisTemplate redisTemplate,
            @Value("${session.cache.ttl-minutes:30}") long ttlMinutes,
            @Value("${session.max-turns:6}") int maxTurns) {
        return new RedisSessionCache(redisTemplate, new SessionCodec(), Duration.ofMinutes(ttlMinutes), maxTurns);
    }

    /** 启用缓存时，对外暴露带缓存的仓储（@Primary 保证业务注入到它）。 */
    @Bean
    @Primary
    @ConditionalOnProperty(name = "session.cache.enabled", havingValue = "true", matchIfMissing = true)
    public SessionRepository cachedSessionRepository(
            @Qualifier("storeSessionRepository") SessionRepository store,
            SessionCache sessionCache) {
        return new CachedSessionRepository(store, sessionCache);
    }

    @Bean
    public SessionStore sessionStore(
            SessionRepository sessionRepository,
            Clock sessionClock,
            @Value("${session.max-turns:6}") int maxTurns) {
        return new SessionStore(sessionRepository, sessionClock, maxTurns);
    }

    /** 同会话串行守卫：防止同一会话并发处理导致历史乱序。 */
    @Bean
    public SessionExecutionGuard sessionExecutionGuard() {
        return new SessionExecutionGuard();
    }
}
