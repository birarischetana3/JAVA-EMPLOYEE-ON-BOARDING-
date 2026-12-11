package com.abinfotech.onboarding.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Small fixed thread pool for building report sections in parallel. Shut down cleanly with the app. */
@Configuration
public class ReportConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService reportExecutor() {
        AtomicInteger n = new AtomicInteger(1);
        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "report-worker-" + n.getAndIncrement());
            t.setDaemon(true);
            return t;
        };
        return Executors.newFixedThreadPool(4, factory);
    }
}
