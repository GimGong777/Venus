package io.venus.execution.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.net.http.HttpClient;
import java.util.concurrent.ThreadPoolExecutor;

/** 执行引擎的基础设施：任务线程池（单线程串行）与 HTTP 客户端。 */
@Configuration(proxyBeanMethods = false)
public class ExecutionConfig {

    /** API 与 UI 共用这一个单线程池，保证任务串行、资源可控。 */
    @Bean("execTaskExecutor")
    public ThreadPoolTaskExecutor execTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("exec-task-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    @Bean
    public HttpClient httpClient(ExecutionProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }
}
