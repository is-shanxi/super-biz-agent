package org.example.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 聊天异步任务线程池配置。
 *
 * <p>关键点：**有界**。核心线程数、最大线程数、队列容量都有上限，
 * 超出后走拒绝策略（AbortPolicy 抛 RejectedExecutionException），
 * 由调用方转换成“服务繁忙”提示，避免高并发下线程无限增长拖垮服务。
 */
@Configuration
public class ChatExecutorConfig {

    @Bean(name = "chatExecutor", destroyMethod = "shutdown")
    public ThreadPoolExecutor chatExecutor(
            @Value("${chat.executor.core-size:8}") int coreSize,
            @Value("${chat.executor.max-size:32}") int maxSize,
            @Value("${chat.executor.queue-capacity:100}") int queueCapacity) {
        return new ThreadPoolExecutor(
                coreSize,
                maxSize,
                60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new ThreadPoolExecutor.AbortPolicy());
    }
}
