package org.example.session;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * MySQL 版会话存储（权威持久化）。
 *
 * <p>表结构见 resources/schema.sql：
 * chat_session 存会话元信息，chat_message 存历史消息（通过 seq 保证顺序）。
 *
 * <p>保存策略：会话窗口很小（默认 6 轮），所以每次 save 采用
 * “更新会话 + 删除旧消息 + 重新插入当前消息”的简单做法，保证与内存状态一致。
 */
public class MysqlSessionRepository implements SessionRepository {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final int maxTurns;

    public MysqlSessionRepository(JdbcTemplate jdbcTemplate, Clock clock, int maxTurns) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.maxTurns = maxTurns;
    }

    @Override
    public Optional<Session> find(String id) {
        List<java.time.Instant> createdAtList = jdbcTemplate.query(
                "SELECT created_at FROM chat_session WHERE id = ?",
                (rs, rowNum) -> rs.getTimestamp("created_at").toInstant(),
                id);
        if (createdAtList.isEmpty()) {
            return Optional.empty();
        }

        Session session = new Session(id, createdAtList.get(0), maxTurns);
        List<Message> messages = jdbcTemplate.query(
                "SELECT role, content FROM chat_message WHERE session_id = ? ORDER BY seq",
                (rs, rowNum) -> new Message(Message.Role.valueOf(rs.getString("role")), rs.getString("content")),
                id);
        session.restoreMessages(messages);

        // 读到即视为一次访问
        session.touch(clock.instant());
        jdbcTemplate.update("UPDATE chat_session SET last_active_at = ? WHERE id = ?",
                Timestamp.from(session.lastAccessAt()), id);

        return Optional.of(session);
    }

    @Override
    @Transactional
    public void save(Session session) {
        jdbcTemplate.update(
                "INSERT INTO chat_session (id, created_at, last_active_at) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE last_active_at = VALUES(last_active_at)",
                session.id(),
                Timestamp.from(session.createdAt()),
                Timestamp.from(session.lastAccessAt()));

        jdbcTemplate.update("DELETE FROM chat_message WHERE session_id = ?", session.id());

        List<Message> messages = session.messages();
        for (int i = 0; i < messages.size(); i++) {
            Message message = messages.get(i);
            jdbcTemplate.update(
                    "INSERT INTO chat_message (session_id, seq, role, content, created_at) VALUES (?, ?, ?, ?, ?)",
                    session.id(), i, message.role().name(), message.content(), Timestamp.from(clock.instant()));
        }
    }

    @Override
    @Transactional
    public void delete(String id) {
        // chat_message 通过外键 ON DELETE CASCADE 一并删除
        jdbcTemplate.update("DELETE FROM chat_session WHERE id = ?", id);
    }
}
