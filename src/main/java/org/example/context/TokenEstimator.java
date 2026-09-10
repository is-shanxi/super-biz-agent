package org.example.context;

/**
 * token 估算接口。
 *
 * 抽象出来是为了将来可替换：现在是本地启发式估算，
 * 以后可以换成调用 DashScope 的 tokenize 接口（更准，但有网络开销）。
 */
public interface TokenEstimator {

    /** 估算一段文本占用的 token 数。 */
    int estimate(String text);
}
