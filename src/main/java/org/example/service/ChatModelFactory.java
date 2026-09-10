package org.example.service;

import org.springframework.ai.chat.model.ChatModel;

/**
 * 对话模型工厂。
 *
 * <p>把「模型从哪来」抽成一个可替换的接缝。之前这段构造逻辑写死在 {@code ChatService} 里，
 * 导致接口层测试只能调用真实大模型——慢、花钱、会撞配额、输出还不确定，等于没有回归测试。
 *
 * <p>抽出来之后，测试可以注入桩实现，全套接口测试就能秒级、免费、可重复地跑。
 * 同时也修掉一个职责问题：{@code ChatService} 本应只管会话与上下文，不该兼管模型构造。
 */
public interface ChatModelFactory {

    /**
     * @param temperature 控制随机性 (0.0-1.0)
     * @param maxToken    最大输出长度
     * @param topP        核采样参数
     * @return 配置好的对话模型
     */
    ChatModel create(double temperature, int maxToken, double topP);
}
