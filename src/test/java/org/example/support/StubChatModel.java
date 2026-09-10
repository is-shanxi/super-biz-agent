package org.example.support;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 测试用模型桩：不联网、不花钱、输出完全确定。
 *
 * <p>API 层回归测试的基石。真实大模型慢（一次 90 秒）、花钱、会撞配额、输出不确定，
 * 拿它做回归等于没有回归。用它替掉之后，全套接口测试可以秒级、免费、可重复执行。
 *
 * <p>返回的 AssistantMessage 不带工具调用，所以 ReactAgent 的「模型→工具」循环会直接结束，
 * 一次模型调用即可跑完一轮对话。
 */
public class StubChatModel implements ChatModel {

    private final String reply;
    private final AtomicInteger callCount = new AtomicInteger();

    public StubChatModel(String reply) {
        this.reply = reply;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        callCount.incrementAndGet();
        return respond();
    }

    /**
     * 必须覆写：{@link ChatModel} 的默认 stream 实现直接抛 UnsupportedOperationException，
     * 而 SSE 接口走的就是这条路。
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        callCount.incrementAndGet();
        return Flux.just(respond());
    }

    private ChatResponse respond() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
    }

    /** 被调用次数，用于断言「某条路径没有打模型」。 */
    public int callCount() {
        return callCount.get();
    }

    /** 归零计数；同一个 Spring 上下文在多个测试间共享，需在用例开始前清理。 */
    public void reset() {
        callCount.set(0);
    }
}
