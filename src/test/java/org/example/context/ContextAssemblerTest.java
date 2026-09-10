package org.example.context;

import org.example.session.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 上下文装配器测试：按 token 预算选择历史，保持轮次完整、最新一轮必留。
 *
 * 每轮成本 = 内容 token + 2 × 每条消息固定开销(4)，此处固定开销取 4：
 *   turn1 你好(2)+你好呀(3) = 5 + 8  = 13
 *   turn2 abcd(1)+efgh(1)  = 2 + 8  = 10
 *   turn3 小明(2)+是的(2)    = 4 + 8  = 12
 */
class ContextAssemblerTest {

    private static final int OVERHEAD = 4;

    private ContextAssembler assembler;
    private List<Message> history;

    @BeforeEach
    void setUp() {
        assembler = new ContextAssembler(new HeuristicTokenEstimator(), OVERHEAD);
        history = new ArrayList<>();
        history.add(new Message(Message.Role.USER, "你好"));
        history.add(new Message(Message.Role.ASSISTANT, "你好呀"));
        history.add(new Message(Message.Role.USER, "abcd"));
        history.add(new Message(Message.Role.ASSISTANT, "efgh"));
        history.add(new Message(Message.Role.USER, "小明"));
        history.add(new Message(Message.Role.ASSISTANT, "是的"));
    }

    @Test
    @DisplayName("预算只够最新一轮时，只保留最新一轮")
    void keepsOnlyLatestTurnWhenTight() {
        List<Message> selected = assembler.selectWithinBudget(history, 12);

        assertEquals(2, selected.size());
        assertEquals("小明", selected.get(0).content());
        assertEquals("是的", selected.get(1).content());
    }

    @Test
    @DisplayName("预算够两轮时，保留最近两轮且按时间正序")
    void keepsRecentTwoTurnsInOrder() {
        List<Message> selected = assembler.selectWithinBudget(history, 22);

        assertEquals(4, selected.size());
        assertEquals("abcd", selected.get(0).content(), "最早保留的应是第二轮的提问");
        assertEquals("是的", selected.get(3).content(), "最新一轮应在最后");
    }

    @Test
    @DisplayName("预算充足时保留全部历史")
    void keepsAllWhenBudgetPlenty() {
        assertEquals(6, assembler.selectWithinBudget(history, 1000).size());
    }

    @Test
    @DisplayName("预算再小也保留最新一轮，避免模型完全没有上下文")
    void alwaysKeepsLatestTurn() {
        List<Message> selected = assembler.selectWithinBudget(history, 1);

        assertEquals(2, selected.size());
        assertEquals("小明", selected.get(0).content());
    }

    @Test
    @DisplayName("空历史返回空")
    void emptyHistoryReturnsEmpty() {
        assertTrue(assembler.selectWithinBudget(List.of(), 100).isEmpty());
    }
}
