package org.example.session;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 测试用的内存版缓存（Cache-Aside 单元测试的替身，不依赖 Redis）。
 */
class InMemorySessionCache implements SessionCache {

    private final Map<String, Session> store = new HashMap<>();

    @Override
    public Optional<Session> get(String id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public void put(Session session) {
        store.put(session.id(), session);
    }

    @Override
    public void evict(String id) {
        store.remove(id);
    }

    boolean contains(String id) {
        return store.containsKey(id);
    }
}
