package org.example.context;

import org.example.session.Message;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * 把会话历史映射成 Spring AI 的对话消息列表。
 *
 * <p>之前历史是被拍平成一段文本塞进 system prompt 的，模型只能看到“转述”；
 * 映射成真正的消息后，模型能以标准的多轮对话格式看到每一轮的提问与回答。
 *
 * <p>当前提问不在这里的历史中（历史只含已完成的轮次），所以由本类追加到最后一条。
 */
public final class ChatMessageMapper {

    private ChatMessageMapper() {
    }

    /**
     * @param history        已完成的历史轮次（按时间从旧到新），可为空
     * @param currentQuestion 用户本次的提问
     * @return 按时间顺序排列的消息列表，最后一条固定是当前提问
     */
    public static List<org.springframework.ai.chat.messages.Message> toMessages(
            List<Message> history, String currentQuestion) {

        List<org.springframework.ai.chat.messages.Message> messages =
                new ArrayList<>(history.size() + 1);

        for (Message message : history) {
            messages.add(switch (message.role()) {
                case USER -> new UserMessage(message.content());
                case ASSISTANT -> new AssistantMessage(message.content());
            });
        }

        messages.add(new UserMessage(currentQuestion));
        return messages;
    }
}
