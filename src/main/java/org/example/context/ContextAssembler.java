package org.example.context;

import org.example.session.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * 上下文装配器：在 token 预算内，从历史中挑选最近且能装下的若干“整轮”对话。
 *
 * <p>规则：
 * <ul>
 *   <li>从最新一轮往前累加，装不下就停（不再看更旧的）；</li>
 *   <li>保持轮次完整（用户+助手一起保留）；</li>
 *   <li>最新一轮永远保留，避免模型完全没有上下文；</li>
 *   <li>返回按时间正序（旧的在前）。</li>
 * </ul>
 */
public class ContextAssembler {

    private final TokenEstimator estimator;
    private final int perMessageOverhead;

    public ContextAssembler(TokenEstimator estimator, int perMessageOverhead) {
        this.estimator = estimator;
        this.perMessageOverhead = perMessageOverhead;
    }

    public List<Message> selectWithinBudget(List<Message> history, int budgetTokens) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }

        // 从末尾往前，每 2 条组成一轮（最新的轮在最前）
        List<List<Message>> turnsNewestFirst = new ArrayList<>();
        int end = history.size();
        while (end > 0) {
            int start = Math.max(0, end - 2);
            turnsNewestFirst.add(history.subList(start, end));
            end = start;
        }

        List<Message> selected = new ArrayList<>();
        int used = 0;
        boolean isNewestTurn = true;
        for (List<Message> turn : turnsNewestFirst) {
            int cost = turnCost(turn);
            if (isNewestTurn || used + cost <= budgetTokens) {
                selected.addAll(0, turn); // 往前插，最终得到时间正序
                used += cost;
                isNewestTurn = false;
            } else {
                break;
            }
        }
        return selected;
    }

    private int turnCost(List<Message> turn) {
        int cost = 0;
        for (Message message : turn) {
            cost += estimator.estimate(message.content()) + perMessageOverhead;
        }
        return cost;
    }
}
