package com.parking.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * SYSTEM DESIGN — Redis Cache Configuration
 *
 * Strategy: Cache-Aside (Lazy Loading)
 *   1. App checks Redis first
 *   2. On miss  → reads from DB read replica → caches result
 *   3. On write → @CacheEvict invalidates stale entries
 *
 * Different TTLs per cache because data staleness tolerance varies:
 *   slotAvailability — 30s  (changes on every booking)
 *   floorSummary     — 60s  (aggregate, slightly stale is OK)
 *   slotCount        — 15s  (near real-time count)
 */
@Configuration
@EnableCaching
public class CacheConfig {

    @Value("${parking.cache.slot-availability-ttl-seconds:30}")
    private long slotAvailabilityTtl;

    @Value("${parking.cache.floor-summary-ttl-seconds:60}")
    private long floorSummaryTtl;

    @Value("${parking.cache.slot-count-ttl-seconds:15}")
    private long slotCountTtl;

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory factory) {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule());

        GenericJackson2JsonRedisSerializer jsonSerializer =
                new GenericJackson2JsonRedisSerializer(mapper);

        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration
                .defaultCacheConfig()
                .serializeValuesWith(
                    RedisSerializationContext.SerializationPair.fromSerializer(jsonSerializer))
                .disableCachingNullValues();

        Map<String, RedisCacheConfiguration> cacheConfigs = new HashMap<>();
        cacheConfigs.put("slotAvailability",
                defaultConfig.entryTtl(Duration.ofSeconds(slotAvailabilityTtl)));
        cacheConfigs.put("floorSummary",
                defaultConfig.entryTtl(Duration.ofSeconds(floorSummaryTtl)));
        cacheConfigs.put("slotCount",
                defaultConfig.entryTtl(Duration.ofSeconds(slotCountTtl)));

        return RedisCacheManager.builder(factory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigs)
                .build();
    }
}
