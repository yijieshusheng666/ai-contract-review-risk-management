package com.aiclm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 异步执行器：整份合同预审并发不超过配置值，条款级并发由审查服务内信号量控制
 */
@Configuration
public class AsyncConfig {

    @Bean("reviewExecutor")
    public Executor reviewExecutor(AppProperties props) {
        int concurrency = Math.max(1, props.getLlm().getContractConcurrency());
        return new ThreadPoolExecutor(concurrency, concurrency, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(200), namedFactory("contract-review-"));
    }

    @Bean("clauseExecutor")
    public Executor clauseExecutor() {
        return new ThreadPoolExecutor(10, 10, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(500), namedFactory("clause-review-"));
    }

    private java.util.concurrent.ThreadFactory namedFactory(String prefix) {
        AtomicInteger counter = new AtomicInteger(1);
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
    }
}
