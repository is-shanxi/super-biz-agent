package org.example.session;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * 会话业务入口。
 *
 * 只负责业务语义（“取或建”、生成会话ID）；真正的存储交给 {@link SessionRepository}。
 * 因此以后把存储换成 Redis/MySQL 时，这个类一行都不用改。
 */
public class SessionStore {

    private final SessionRepository repository;
    private final Clock clock;
    private final int maxTurns;

    public SessionStore(SessionRepository repository, Clock clock, int maxTurns) {
        this.repository = repository;
        this.clock = clock;
        this.maxTurns = maxTurns;
    }

    /**
     * 取得或创建会话。
     *
     * 如果传入的 id 为空，说明客户端没有会话ID：由服务端生成一个并作为返回值返回，
     * 客户端下次带着它回来才能取回同一个会话，历史才不会丢。
     */
    public Session getOrCreate(String id) {
        String sessionId = (id == null || id.isBlank()) ? UUID.randomUUID().toString() : id;
        return repository.find(sessionId).orElseGet(() -> {
            Session session = new Session(sessionId, clock.instant(), maxTurns);
            repository.save(session);
            return session;
        });
    }

    /** 查找会话（只读，不存在时不会创建）。 */
    public Optional<Session> find(String id) {
        return repository.find(id);
    }

    /** 追加一轮对话并保存到存储。 */
    public void appendTurn(Session session, String userContent, String assistantContent) {
        session.addTurn(userContent, assistantContent);
        session.touch(clock.instant());
        repository.save(session);
    }

    /** 清空指定会话的历史；会话不存在返回 false。 */
    public boolean clear(String id) {
        return repository.find(id).map(session -> {
            session.clearMessages();
            repository.save(session);
            return true;
        }).orElse(false);
    }
}
