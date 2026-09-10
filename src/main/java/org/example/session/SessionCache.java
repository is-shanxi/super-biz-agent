package org.example.session;

import java.util.Optional;

/**
 * 会话缓存接口（加速读取，非权威存储）。
 *
 * 与 {@link SessionRepository} 的区别：缓存允许丢失，丢了会回源权威存储。
 */
public interface SessionCache {

    Optional<Session> get(String id);

    void put(Session session);

    void evict(String id);
}
