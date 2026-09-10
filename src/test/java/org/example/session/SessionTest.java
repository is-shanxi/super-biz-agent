package org.example.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Session 领域模型测试：历史消息顺序与滑动窗口。
 */
class SessionTest {

    private static final Instant T0 = Instant.parse("2026-09-10T00:00:00Z");

    @Test
    @DisplayName("addTurn 按顺序保存用户消息与助手消息")
    void addTurnKeepsUserThenAssistant() {
        Session session = new Session("s1", T0, 6);

        session.addTurn("你好", "你好，有什么可以帮你？");

        List<Message> messages = session.messages();
        assertEquals(2, messages.size());
        assertEquals(Message.Role.USER, messages.get(0).role());
        assertEquals("你好", messages.get(0).content());
        assertEquals(Message.Role.ASSISTANT, messages.get(1).role());
        assertEquals("你好，有什么可以帮你？", messages.get(1).content());
    }

    @Test
    @DisplayName("超出窗口时只保留最近 maxTurns 对消息")
    void keepsOnlyRecentTurns() {
        Session session = new Session("s1", T0, 2);

        session.addTurn("q1", "a1");
        session.addTurn("q2", "a2");
        session.addTurn("q3", "a3"); // 触发淘汰：q1/a1 应被丢弃

        List<Message> messages = session.messages();
        assertEquals(4, messages.size(), "窗口 2 对 = 4 条消息");
        assertEquals("q2", messages.get(0).content(), "最旧的 q1 应被丢弃");
        assertEquals("q3", messages.get(2).content());
        assertEquals("a3", messages.get(3).content());
    }

    @Test
    @DisplayName("messages 返回只读副本，外部无法修改会话内部数据")
    void messagesAreUnmodifiable() {
        Session session = new Session("s1", T0, 6);
        session.addTurn("q", "a");

        assertThrows(UnsupportedOperationException.class, () -> session.messages().clear());
    }

    @Test
    @DisplayName("clearMessages 清空历史但保留会话")
    void clearMessagesEmptiesHistory() {
        Session session = new Session("s1", T0, 6);
        session.addTurn("q", "a");

        session.clearMessages();

        assertTrue(session.messages().isEmpty());
    }
}
