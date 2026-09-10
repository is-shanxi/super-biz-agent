package org.example.context;

import org.example.session.Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 消息映射测试：把会话历史映射为 Spring AI 的消息列表，并在末尾追加当前提问。
 *
 * <p>这里的“历史”是 {@code org.example.session.Message}，
 * 目标是 {@code org.springframework.ai.chat.messages.Message}（UserMessage / AssistantMessage）。
 */
class ChatMessageMapperTest {

    @Test
    @DisplayName("用户/助手角色分别映射为 UserMessage/AssistantMessage，顺序不变")
    void mapsRolesInOrder() {
        List<Message> history = List.of(
                new Message(Message.Role.USER, "我叫小明"),
                new Message(Message.Role.ASSISTANT, "你好小明"),
                new Message(Message.Role.USER, "我喜欢吃苹果"),
                new Message(Message.Role.ASSISTANT, "记住啦"));

        List<org.springframework.ai.chat.messages.Message> messages =
                ChatMessageMapper.toMessages(history, "我喜欢吃什么？");

        // 4 条历史 + 1 条当前提问
        assertEquals(5, messages.size());
        assertInstanceOf(org.springframework.ai.chat.messages.UserMessage.class, messages.get(0));
        assertInstanceOf(org.springframework.ai.chat.messages.AssistantMessage.class, messages.get(1));
        assertInstanceOf(org.springframework.ai.chat.messages.UserMessage.class, messages.get(2));
        assertInstanceOf(org.springframework.ai.chat.messages.AssistantMessage.class, messages.get(3));
        for (int i = 0; i < history.size(); i++) {
            assertEquals(history.get(i).content(), messages.get(i).getText(),
                    "第 " + i + " 条内容应原样保留");
        }
    }

    @Test
    @DisplayName("当前提问作为最后一条 UserMessage 追加")
    void appendsCurrentQuestionLast() {
        List<Message> history = List.of(
                new Message(Message.Role.USER, "我叫小明"),
                new Message(Message.Role.ASSISTANT, "你好小明"));

        List<org.springframework.ai.chat.messages.Message> messages =
                ChatMessageMapper.toMessages(history, "我叫什么？");

        org.springframework.ai.chat.messages.Message last = messages.get(messages.size() - 1);
        assertInstanceOf(org.springframework.ai.chat.messages.UserMessage.class, last);
        assertEquals("我叫什么？", last.getText());
    }

    @Test
    @DisplayName("空历史只产生当前提问一条消息")
    void emptyHistoryYieldsOnlyQuestion() {
        List<org.springframework.ai.chat.messages.Message> messages =
                ChatMessageMapper.toMessages(List.of(), "现在几点？");

        assertEquals(1, messages.size());
        assertInstanceOf(org.springframework.ai.chat.messages.UserMessage.class, messages.get(0));
        assertEquals("现在几点？", messages.get(0).getText());
    }

    @Test
    @DisplayName("不修改传入的历史列表")
    void doesNotMutateHistory() {
        List<Message> history = new ArrayList<>();
        history.add(new Message(Message.Role.USER, "你好"));
        history.add(new Message(Message.Role.ASSISTANT, "你好呀"));

        ChatMessageMapper.toMessages(history, "新问题");

        assertEquals(2, history.size(), "映射不应向原始历史追加任何内容");
    }
}
