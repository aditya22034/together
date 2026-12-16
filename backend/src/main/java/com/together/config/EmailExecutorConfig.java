package com.together.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class EmailExecutorConfig {
    @Bean
    ThreadPoolTaskExecutor accountEmailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("account-mail-");
        executor.setRejectedExecutionHandler((task, pool) -> org.slf4j.LoggerFactory.getLogger(EmailExecutorConfig.class)
                .warn("Account email queue is full."));
        return executor;
    }
}
