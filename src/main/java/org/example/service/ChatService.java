package org.example.service;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.springframework.ai.chat.model.ChatModel;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import org.example.agent.tool.DateTimeTools;
import org.example.agent.tool.InternalDocsTools;
import org.example.agent.tool.QueryLogsTools;
import org.example.agent.tool.QueryMetricsTools;
import org.example.context.ChatMessageMapper;
import org.example.context.ContextAssembler;
import org.example.context.ContextBudget;
import org.example.context.LongMessageTruncator;
import org.example.context.TokenEstimator;
import org.example.context.ToolSchemaCostCalculator;
import org.example.session.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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

    /** 模型构造的接缝：生产用 DashScope 兼容实现，测试可注入桩。 */
    @Autowired
    private ChatModelFactory chatModelFactory;

    @Autowired
    private ContextAssembler contextAssembler;

    @Autowired
    private TokenEstimator tokenEstimator;

    @Autowired
    private ToolSchemaCostCalculator toolSchemaCostCalculator;

    @Autowired
    private ContextBudget contextBudget;

    @Autowired
    private LongMessageTruncator longMessageTruncator;

    /**
     * 创建 ChatModel，具体由 {@link ChatModelFactory} 决定（生产为 DashScope 兼容实现）。
     *
     * @param temperature 控制随机性 (0.0-1.0)
     * @param maxToken    最大输出长度
     * @param topP        核采样参数
     */
    public ChatModel createChatModel(double temperature, int maxToken, double topP) {
        return chatModelFactory.create(temperature, maxToken, topP);
    }

    /**
     * 创建标准对话 ChatModel（默认参数）
     */
    public ChatModel createStandardChatModel() {
        return createChatModel(0.7, 2000, 0.9);
    }

    /**
     * 准备本次请求要发给模型的一切：系统提示词 + 多轮消息。
     *
     * <p>处理顺序：截断超长单条消息 → 按预算挑历史 → 组装消息。
     * 预算由 {@link ContextBudget} 计算：总输入额度扣掉输出预留、安全余量、
     * 系统指令、当前提问与工具 schema 之后，剩下的才给历史。
     *
     * <p>历史若因预算不足被丢弃，会在系统提示词里补一句说明，
     * 免得模型面对不完整的上下文硬答“你没告诉过我”。
     *
     * @param history  会话的全部历史消息（按时间从旧到新）
     * @param question 用户本次提问
     */
    public PreparedConversation prepareConversation(List<Message> history, String question) {
        String trimmedQuestion = longMessageTruncator.truncate(question);
        int truncatedCount = trimmedQuestion.length() == question.length() ? 0 : 1;
        List<Message> trimmedHistory = new ArrayList<>(history.size());
        for (Message message : history) {
            String content = longMessageTruncator.truncate(message.content());
            if (content.length() != message.content().length()) {
                truncatedCount++;
            }
            trimmedHistory.add(new Message(message.role(), content));
        }

        int instructionsTokens = tokenEstimator.estimate(buildInstructions());
        int questionTokens = tokenEstimator.estimate(trimmedQuestion);
        int toolSchemaTokens = toolSchemaCostCalculator.totalCost(resolveToolCallbacks());
        // 当前提问也是本次输入，必须占预算，否则长提问一样能击穿
        int historyBudget = contextBudget.historyBudget(
                instructionsTokens + questionTokens, toolSchemaTokens);

        ContextAssembler.Selection selection = contextAssembler.select(trimmedHistory, historyBudget);
        logger.info("上下文预算：指令 {} + 提问 {} + 工具 schema {} token，历史预算 {} token；"
                        + "候选 {} 条，选中 {} 条（用完 {}/{} token），丢弃最早 {} 条，截断 {} 条超长消息",
                instructionsTokens, questionTokens, toolSchemaTokens, historyBudget,
                trimmedHistory.size(), selection.messages().size(),
                selection.usedTokens(), historyBudget, selection.droppedMessages(), truncatedCount);

        String systemPrompt = buildInstructions();
        if (selection.droppedMessages() > 0) {
            systemPrompt += "更早的对话内容因长度限制已省略；若用户问及更早的内容，请如实说明你已看不到。\n\n";
        }

        return new PreparedConversation(systemPrompt,
                ChatMessageMapper.toMessages(selection.messages(), trimmedQuestion));
    }

    /**
     * 本次请求的完整输入。
     *
     * @param systemPrompt 系统提示词
     * @param messages     多轮消息（预算内选中的历史 + 当前提问）
     */
    public record PreparedConversation(String systemPrompt,
                                       List<org.springframework.ai.chat.messages.Message> messages) {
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
     * 解析本次请求会注册的全部工具：方法工具（{@code @Tool} 注解）+ MCP 工具。
     *
     * <p>工具的“注册”和“计入预算”共用这一份列表，避免将来加了工具、预算却没跟上。
     *
     * @return 全部工具回调
     */
    public ToolCallback[] resolveToolCallbacks() {
        List<ToolCallback> all = new ArrayList<>();
        all.addAll(List.of(ToolCallbacks.from(buildMethodToolsArray())));
        all.addAll(List.of(getToolCallbacks()));
        return all.toArray(new ToolCallback[0]);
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
                // 与预算计数用同一份工具列表
                .tools(resolveToolCallbacks())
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
