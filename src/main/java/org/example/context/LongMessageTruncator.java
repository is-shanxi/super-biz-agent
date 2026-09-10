package org.example.context;

/**
 * 单条超长消息截断。
 *
 * <p>防止用户粘贴超大文本（日志/堆栈/文档）把整轮输入预算一次性击穿。
 * 策略是保留开头 + 追加标记：日志、报错、堆栈的关键信息都在开头。
 *
 * <p>只影响本次发给模型的内容，不改变会话里存的那份原文。
 */
public class LongMessageTruncator {

    /** 截断标记。 */
    public static final String TRUNCATION_MARKER = "…（内容过长已截断）";

    private final TokenEstimator estimator;
    private final int maxTokens;

    public LongMessageTruncator(TokenEstimator estimator, int maxTokens) {
        this.estimator = estimator;
        this.maxTokens = maxTokens;
    }

    /**
     * @param content 原始内容；可为 null
     * @return 未超限时原样返回；超限时返回「最大可用前缀 + 截断标记」
     */
    public String truncate(String content) {
        if (content == null || content.isEmpty()) {
            return content;
        }
        if (estimator.estimate(content) <= maxTokens) {
            return content;
        }

        int prefixBudget = Math.max(0, maxTokens - estimator.estimate(TRUNCATION_MARKER));
        int cut = largestPrefixWithin(content, prefixBudget);
        return content.substring(0, cut) + TRUNCATION_MARKER;
    }

    /**
     * 二分查找最长的、估算不超过 {@code budget} 的前缀长度。
     *
     * <p>估算值对前缀单调不减，所以可以二分。
     */
    private int largestPrefixWithin(String content, int budget) {
        int low = 0;
        int high = content.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (estimator.estimate(content.substring(0, mid)) <= budget) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        // 不要把代理对（emoji 等）劈成半个字符
        if (low > 0 && low < content.length() && Character.isHighSurrogate(content.charAt(low - 1))) {
            low--;
        }
        return low;
    }
}
