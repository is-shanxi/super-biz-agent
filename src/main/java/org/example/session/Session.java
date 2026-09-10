package org.example.session;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话领域模型：一份对话数据。
 *
 * 只描述“会话是什么”，不关心“存在哪里”（内存/Redis/MySQL）。
 * 负责维护历史消息，并保证不超过窗口大小（最近 maxTurns 对对话）。
 */
public class Session {

    private final String id;
    private final Instant createdAt;
    private volatile Instant lastAccessAt;

    /** 窗口大小：保留最近多少“对”消息（一对 = 用户问 + 助手答）。 */
    private final int maxTurns;

    /** 历史消息。读写都在 synchronized 方法内，保证并发安全。 */
    private final List<Message> messages = new ArrayList<>();

    public Session(String id, Instant createdAt, int maxTurns) {
        this.id = id;
        this.createdAt = createdAt;
        this.lastAccessAt = createdAt;
        this.maxTurns = maxTurns;
    }

    public String id() {
        return id;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant lastAccessAt() {
        return lastAccessAt;
    }

    /** 追加一轮对话（用户问 + 助手答），并按窗口大小淘汰最旧的消息。 */
    public synchronized void addTurn(String userContent, String assistantContent) {
        messages.add(new Message(Message.Role.USER, userContent));
        messages.add(new Message(Message.Role.ASSISTANT, assistantContent));
        trimToWindow();
    }

    /** 返回当前历史消息的只读副本，外部无法篡改内部数据。 */
    public synchronized List<Message> messages() {
        return List.copyOf(messages);
    }

    /** 清空历史消息（保留会话本身）。 */
    public synchronized void clearMessages() {
        messages.clear();
    }

    /** 从存储重建历史消息（加载时使用）。包内可见，只应由存储实现调用。 */
    synchronized void restoreMessages(List<Message> restored) {
        messages.clear();
        messages.addAll(restored);
    }

    /** 只保留最近 maxTurns 对消息。 */
    private void trimToWindow() {
        int maxMessages = maxTurns * 2;
        while (messages.size() > maxMessages) {
            messages.remove(0);
        }
    }

    /** 记录一次访问，用于判断空闲是否超时。包内可见，仅存储实现会调用。 */
    void touch(Instant now) {
        this.lastAccessAt = now;
    }
}
