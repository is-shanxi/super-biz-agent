package org.example.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionCodec JSON 编解码测试（纯逻辑，不依赖 Redis）。
 */
class SessionCodecTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");

    private final SessionCodec codec = new SessionCodec();

    @Test
    @DisplayName("编码再解码后，会话字段与消息完整保留")
    void roundTripKeepsAllFields() {
        Session session = new Session("s1", T0, 6);
        session.addTurn("你好", "你好呀");
        session.touch(T0.plusSeconds(5));

        Session decoded = codec.decode(codec.encode(session), 6);

        assertEquals("s1", decoded.id());
        assertEquals(T0, decoded.createdAt());
        assertEquals(T0.plusSeconds(5), decoded.lastAccessAt());
        assertEquals(2, decoded.messages().size());
        assertEquals(Message.Role.USER, decoded.messages().get(0).role());
        assertEquals("你好", decoded.messages().get(0).content());
        assertEquals(Message.Role.ASSISTANT, decoded.messages().get(1).role());
        assertEquals("你好呀", decoded.messages().get(1).content());
    }

    @Test
    @DisplayName("解码后的会话沿用传入的窗口大小")
    void decodedSessionKeepsWindow() {
        Session session = new Session("s1", T0, 6);
        session.addTurn("q1", "a1");

        Session decoded = codec.decode(codec.encode(session), 1);
        decoded.addTurn("q2", "a2"); // 窗口=1，应只保留最后一轮

        assertEquals(2, decoded.messages().size());
        assertEquals("q2", decoded.messages().get(0).content());
    }
}
