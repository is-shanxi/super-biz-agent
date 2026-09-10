package org.example.session;

import java.util.Optional;

/**
 * 会话存储接口（持久化契约）。
 *
 * 业务层只依赖这个接口，不关心底层是内存、Redis 还是 MySQL。
 * 这样以后换存储只需要新增一个实现，业务代码不用改。
 */
public interface SessionRepository {

    /** 按ID查找会话；找到时应刷新其“最近访问时间”。 */
    Optional<Session> find(String id);

    /** 保存（新增或更新）会话。 */
    void save(Session session);

    /** 删除会话。 */
    void delete(String id);
}
