package org.example.context;

/**
 * 输入预算计算：在总输入额度内，算出还能放多少历史。
 *
 * <p>顺序：总输入预算 → 扣掉输出预留 → 乘安全余量 → 扣掉系统指令与工具 schema。
 *
 * <p>安全余量是给估算误差留的：{@link TokenEstimator} 是启发式估算，与真实分词
 * 有偏差，把预算用满容易触到模型上限。
 */
public class ContextBudget {

    private final int maxInputTokens;
    private final int reserveOutputTokens;
    /** 安全余量，千分比（0.85 → 850）。用整数存储避免浮点误差。 */
    private final int safetyPermille;

    public ContextBudget(int maxInputTokens, int reserveOutputTokens, double safetyMarginRatio) {
        this.maxInputTokens = maxInputTokens;
        this.reserveOutputTokens = reserveOutputTokens;
        this.safetyPermille = (int) Math.round(safetyMarginRatio * 1000);
    }

    /**
     * @param instructionsTokens 系统指令占用的 token
     * @param toolSchemaTokens   工具定义占用的 token
     * @return 可分配给历史消息的 token；不敷使用时返回 0
     */
    public int historyBudget(int instructionsTokens, int toolSchemaTokens) {
        int usableInput = maxInputTokens - reserveOutputTokens;
        if (usableInput <= 0) {
            return 0;
        }
        int effectiveInput = (int) ((long) usableInput * safetyPermille / 1000);
        return Math.max(0, effectiveInput - instructionsTokens - toolSchemaTokens);
    }
}
