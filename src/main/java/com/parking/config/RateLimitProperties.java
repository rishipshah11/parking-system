package com.parking.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Binds parking.rate-limit.* from application.yml.
 * Injected into RateLimitingFilter.
 */
@Data
@Component
@ConfigurationProperties(prefix = "parking.rate-limit")
public class RateLimitProperties {

    private LimitSpec api     = new LimitSpec(100, 100);
    private LimitSpec booking = new LimitSpec(10, 10);

    @Data
    public static class LimitSpec {
        private long capacity;
        private long refillPerMinute;

        public LimitSpec() {}

        public LimitSpec(long capacity, long refillPerMinute) {
            this.capacity       = capacity;
            this.refillPerMinute = refillPerMinute;
        }
    }
}
