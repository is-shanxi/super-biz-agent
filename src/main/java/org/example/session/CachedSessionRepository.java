package org.example.session;

import java.util.Optional;

/**
 * 带缓存的会话存储（Cache-Aside 模式）。
 *
 * <p>权威存储是 {@code store}，{@code cache} 只用于加速读取：
 * <ul>
 *   <li>读：先查缓存，未命中回源 store，并把结果写回缓存；</li>
 *   <li>写：先写 store（权威），再更新缓存；</li>
 *   <li>删：先删 store，再让缓存失效。</li>
 * </ul>
 * 缓存丢失不影响正确性，只会退化为一次回源查询。
 */
public class CachedSessionRepository implements SessionRepository {

    private final SessionRepository store;
    private final SessionCache cache;

    public CachedSessionRepository(SessionRepository store, SessionCache cache) {
        this.store = store;
        this.cache = cache;
    }

    @Override
    public Optional<Session> find(String id) {
        Optional<Session> cached = cache.get(id);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<Session> loaded = store.find(id);
        loaded.ifPresent(cache::put);
        return loaded;
    }

    @Override
    public void save(Session session) {
        store.save(session);
        cache.put(session);
    }

    @Override
    public void delete(String id) {
        store.delete(id);
        cache.evict(id);
    }
}
