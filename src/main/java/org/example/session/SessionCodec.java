package org.example.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话与 JSON 之间的编解码（用于 Redis 缓存）。
 *
 * 只序列化必要字段（id/时间/消息），避免把内部实现细节写进缓存。
 */
public class SessionCodec {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    public String encode(Session session) {
        try {
            List<MessageJson> messages = session.messages().stream()
                    .map(m -> new MessageJson(m.role().name(), m.content()))
                    .toList();
            SessionJson json = new SessionJson(
                    session.id(), session.createdAt(), session.lastAccessAt(), messages);
            return mapper.writeValueAsString(json);
        } catch (Exception e) {
            throw new IllegalStateException("会话序列化失败: " + session.id(), e);
        }
    }

    public Session decode(String json, int maxTurns) {
        try {
            SessionJson data = mapper.readValue(json, SessionJson.class);
            Session session = new Session(data.id(), data.createdAt(), maxTurns);
            List<Message> messages = new ArrayList<>();
            if (data.messages() != null) {
                for (MessageJson m : data.messages()) {
                    messages.add(new Message(Message.Role.valueOf(m.role()), m.content()));
                }
            }
            session.restoreMessages(messages);
            if (data.lastAccessAt() != null) {
                session.touch(data.lastAccessAt());
            }
            return session;
        } catch (Exception e) {
            throw new IllegalStateException("会话反序列化失败", e);
        }
    }

    /** 序列化用的中间结构。 */
    public record SessionJson(String id, Instant createdAt, Instant lastAccessAt, List<MessageJson> messages) {
    }

    public record MessageJson(String role, String content) {
    }
}
