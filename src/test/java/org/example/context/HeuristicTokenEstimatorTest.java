package org.example.context;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * token 估算规则测试（纯逻辑，不依赖网络/模型）。
 */
class HeuristicTokenEstimatorTest {

    private final HeuristicTokenEstimator estimator = new HeuristicTokenEstimator();

    @Test
    @DisplayName("空文本或 null 估算为 0")
    void emptyTextIsZero() {
        assertEquals(0, estimator.estimate(""));
        assertEquals(0, estimator.estimate(null));
    }

    @Test
    @DisplayName("中文按 1 字 1 token 估算")
    void chineseCharsCountAsOneEach() {
        assertEquals(2, estimator.estimate("你好"));
        assertEquals(5, estimator.estimate("上下文管理")); // 5 个汉字 = 5 token
    }

    @Test
    @DisplayName("英文按 4 字符 1 token，向上取整")
    void englishCharsGroupByFour() {
        assertEquals(1, estimator.estimate("a"));
        assertEquals(1, estimator.estimate("abcd"));
        assertEquals(2, estimator.estimate("abcde"));
    }

    @Test
    @DisplayName("中英混排分别计算")
    void mixedText() {
        assertEquals(3, estimator.estimate("你好abcd")); // 2 + 1
    }
}
