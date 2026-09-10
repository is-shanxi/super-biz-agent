package org.example.service;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 经 DashScope 的 OpenAI 兼容接口创建对话模型。
 *
 * <p>从 {@code ChatService} 搬出来，逻辑一字未改，只是换了位置。
 */
@Component
public class OpenAiChatModelFactory implements ChatModelFactory {

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    /** DashScope 的 OpenAI 兼容端点（不含 /v1，SDK 会自动追加 /v1/chat/completions）。 */
    @Value("${chat.compatible.base-url:https://dashscope.aliyuncs.com/compatible-mode}")
    private String compatibleBaseUrl;

    /**
     * 对话模型名称。优先读 chat.model；未配置时回退到 rag.model，再回退 qwen-plus。
     * 这样切换模型只需改配置，无需改代码。
     */
    @Value("${chat.model:${rag.model:qwen-plus}}")
    private String chatModelName;

    @Override
    public ChatModel create(double temperature, int maxToken, double topP) {
        OpenAiApi openAiApi = OpenAiApi.builder()
                .baseUrl(compatibleBaseUrl)
                .apiKey(dashScopeApiKey)
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(chatModelName)
                        .temperature(temperature)
                        .maxTokens(maxToken)
                        .topP(topP)
                        .build())
                .build();
    }
}
