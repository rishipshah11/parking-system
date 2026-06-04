package com.parking.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SYSTEM DESIGN — Redisson Client for Distributed Locking
 *
 * Redisson wraps Redis with high-level Java objects:
 *   RLock  → distributed reentrant lock (used for slot allocation)
 *   RSemaphore, RMap, etc. available for future use
 *
 * Uses single-server config (for local/dev).
 * In production with Redis Sentinel or Redis Cluster,
 * switch to: config.useSentinelServers() or config.useClusterServers()
 */
@Configuration
public class RedissonConfig {

    @Value("${spring.data.redis.host:localhost}")
    private String redisHost;

    @Value("${spring.data.redis.port:6379}")
    private int redisPort;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();
        String redisUrl = "redis://" + redisHost + ":" + redisPort;

        config.useSingleServer()
              .setAddress(redisUrl)
              .setConnectionMinimumIdleSize(2)
              .setConnectionPoolSize(10)
              .setConnectTimeout(3000)
              .setTimeout(3000);

        if (redisPassword != null && !redisPassword.isBlank()) {
            config.useSingleServer().setPassword(redisPassword);
        }

        return Redisson.create(config);
    }
}
