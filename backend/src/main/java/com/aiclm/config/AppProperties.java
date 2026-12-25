package com.aiclm.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 外部化配置：地址、密钥与阈值均不硬编码
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Storage storage = new Storage();
    private Llm llm = new Llm();
    private Job job = new Job();
    private Cors cors = new Cors();

    @Data
    public static class Jwt {
        private String secret;
        private int accessTokenMinutes;
        private int refreshTokenHours;
        private int idleMinutes;
    }

    @Data
    public static class Storage {
        private String root;
    }

    @Data
    public static class Llm {
        private boolean enabled;
        private String baseUrl;
        private String apiKey;
        private String model;
        private int connectTimeoutMs;
        private int readTimeoutMs;
        private int clauseConcurrency;
        private int contractConcurrency;
        private int taskTimeoutSeconds;
    }

    @Data
    public static class Job {
        private String alertScanCron;
        private String alertRetryCron;
        private String approvalTimeoutCron;
        private String weeklyDigestCron;
    }

    @Data
    public static class Cors {
        private String allowedOrigins;
    }
}
