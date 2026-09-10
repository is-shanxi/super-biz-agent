package org.example.context;

/**
 * 启发式 token 估算。
 *
 * <p>规则：中日韩字符约 1 字 1 token；其余字符约 4 字符 1 token（向上取整）。
 * 这是本地估算，不调网络，够用来做上下文预算；需要精确时可换成 tokenize 接口实现。
 */
public class HeuristicTokenEstimator implements TokenEstimator {

    @Override
    public int estimate(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int tokens = 0;
        int nonCjkRun = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isCjk(c)) {
                // 遇到中文字符，先把之前累积的非中文字符结算掉
                if (nonCjkRun > 0) {
                    tokens += ceilDivByFour(nonCjkRun);
                    nonCjkRun = 0;
                }
                tokens += 1;
            } else {
                nonCjkRun++;
            }
        }
        if (nonCjkRun > 0) {
            tokens += ceilDivByFour(nonCjkRun);
        }
        return tokens;
    }

    private static int ceilDivByFour(int value) {
        return (value + 3) / 4;
    }

    private static boolean isCjk(char c) {
        Character.UnicodeScript script = Character.UnicodeScript.of(c);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || script == Character.UnicodeScript.HANGUL;
    }
}
