package org.example.service;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import org.example.agent.tool.DateTimeTools;
import org.example.agent.tool.InternalDocsTools;
import org.example.agent.tool.QueryLogsTools;
import org.example.agent.tool.QueryMetricsTools;
import org.example.context.ChatMessageMapper;
import org.example.context.ContextAssembler;
import org.example.context.TokenEstimator;
import org.example.session.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 聊天服务
 * 封装 ReactAgent 对话的公共逻辑，包括模型创建、系统提示词构建、Agent 配置等
 */
@Service
public class ChatService {

    private static final Logger logger = LoggerFactory.getLogger(ChatService.class);

    @Autowired
    private InternalDocsTools internalDocsTools;

    @Autowired
    private DateTimeTools dateTimeTools;

    @Autowired
    private QueryMetricsTools queryMetricsTools;

    @Autowired(required = false)  // Mock 模式下才注册，所以设置为 optional,真实环境通过mcp配置注入
    private QueryLogsTools queryLogsTools;

    @Autowired
    private ToolCallbackProvider tools;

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

    @Autowired
    private ContextAssembler contextAssembler;

    @Autowired
    private TokenEstimator tokenEstimator;

    /** 单次请求输入总预算（含系统提示 + 历史）。 */
    @Value("${context.max-input-tokens:8000}")
    private int maxInputTokens;

    /** 为模型回答预留的 token。 */
    @Value("${context.reserve-output-tokens:2000}")
    private int reserveOutputTokens;

    /**
     * 创建 ChatModel（经 DashScope 的 OpenAI 兼容接口调用，模型见 chat.model）。
     * @param temperature 控制随机性 (0.0-1.0)
     * @param maxToken 最大输出长度
     * @param topP 核采样参数
     */
    public ChatModel createChatModel(double temperature, int maxToken, double topP) {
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

    /**
     * 创建标准对话 ChatModel（默认参数）
     */
    public ChatModel createStandardChatModel() {
        return createChatModel(0.7, 2000, 0.9);
    }

    /**
     * 构建系统提示词（只有指令，不再拼接历史）。
     *
     * <p>历史已改为按标准多轮消息传给模型（见 {@link #buildConversation}），
     * 所以系统提示词里不再出现“--- 对话历史 ---”这类转述文本。
     */
    public String buildSystemPrompt() {
        return buildInstructions();
    }

    /**
     * 构建本次请求要发给模型的完整消息列表：预算内选中的历史 + 当前提问。
     *
     * <p>预算 = max-input-tokens - reserve-output-tokens - 系统指令自身占用；
     * 在这个预算内，从最近的对话往前尽量多放（见 {@link ContextAssembler}）。
     *
     * @param history  会话的全部历史消息（按时间从旧到新）
     * @param question 用户本次提问
     * @return 按时间顺序排列的消息列表，最后一条是当前提问
     */
    public List<org.springframework.ai.chat.messages.Message> buildConversation(
            List<Message> history, String question) {
        int historyBudget = Math.max(0,
                maxInputTokens - reserveOutputTokens - tokenEstimator.estimate(buildInstructions()));
        List<Message> selected = contextAssembler.selectWithinBudget(history, historyBudget);
        logger.info("上下文预算：候选 {} 条历史，按 {} token 预算选中 {} 条",
                history.size(), historyBudget, selected.size());
        return ChatMessageMapper.toMessages(selected, question);
    }

    /** 系统指令（不含历史），用于构建提示词并计入预算。 */
    private String buildInstructions() {
        return "你是一个专业的智能助手，可以获取当前时间、查询天气信息、搜索内部文档知识库，以及查询 Prometheus 告警信息。\n"
                + "当用户询问时间相关问题时，使用 getCurrentDateTime 工具。\n"
                + "当用户需要查询公司内部文档、流程、最佳实践或技术指南时，使用 queryInternalDocs 工具。\n"
                + "当用户需要查询 Prometheus 告警、监控指标或系统告警状态时，使用 queryPrometheusAlerts 工具。\n"
                + "当用户需要查询腾讯云日志时，请调用腾讯云mcp服务查询,默认查询地域ap-guangzhou,查询时间范围为近一个月。\n\n";
    }

    /**
     * 动态构建方法工具数组
     * 根据 cls.mock-enabled 决定是否包含 QueryLogsTools
     */
    public Object[] buildMethodToolsArray() {
        if (queryLogsTools != null) {
            // Mock 模式：包含 QueryLogsTools
            return new Object[]{dateTimeTools, internalDocsTools, queryMetricsTools, queryLogsTools};
        } else {
            // 真实模式：不包含 QueryLogsTools（由 MCP 提供日志查询功能）
            return new Object[]{dateTimeTools, internalDocsTools, queryMetricsTools};
        }
    }

    /**
     * 获取工具回调列表，mcp服务提供的工具
     */
    public ToolCallback[] getToolCallbacks() {
        return tools.getToolCallbacks();
    }

    /**
     * 记录可用工具列表：mcp服务提供的工具
     */
    public void logAvailableTools() {
        ToolCallback[] toolCallbacks = tools.getToolCallbacks();
        logger.info("可用工具列表:");
        for (ToolCallback toolCallback : toolCallbacks) {
            logger.info(">>> {}", toolCallback.getToolDefinition().name());
        }
    }

    /**
     * 创建 ReactAgent
     * @param chatModel 聊天模型
     * @param systemPrompt 系统提示词
     * @return 配置好的 ReactAgent
     */
    public ReactAgent createReactAgent(ChatModel chatModel, String systemPrompt) {
        return ReactAgent.builder()
                .name("intelligent_assistant")
                .model(chatModel)
                .systemPrompt(systemPrompt)
                .methodTools(buildMethodToolsArray())
                .tools(getToolCallbacks())
                .build();
    }

    /**
     * 执行 ReactAgent 对话（非流式）
     * @param agent ReactAgent 实例
     * @param messages 多轮消息（历史 + 当前提问）
     * @return AI 回复
     */
    public String executeChat(ReactAgent agent, List<org.springframework.ai.chat.messages.Message> messages)
            throws GraphRunnerException {
        logger.info("执行 ReactAgent.call() - 自动处理工具调用，消息数: {}", messages.size());
        var response = agent.call(messages);
        String answer = response.getText();
        logger.info("ReactAgent 对话完成，答案长度: {}", answer.length());
        return answer;
    }
}
