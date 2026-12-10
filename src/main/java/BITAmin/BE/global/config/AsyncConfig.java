package BITAmin.BE.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String PDF_EXECUTOR = "pdfCompressionExecutor";

    /**
     * Ghostscript는 메모리를 많이 써서 한 번에 하나씩만 돌립니다(서버 메모리 512MB).
     * 대기가 꽉 차면 압축을 건너뛰고 원본을 그대로 둡니다.
     */
    @Bean(name = PDF_EXECUTOR)
    public Executor pdfCompressionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(5);
        executor.setThreadNamePrefix("pdf-gs-");
        executor.initialize();
        return executor;
    }
}
