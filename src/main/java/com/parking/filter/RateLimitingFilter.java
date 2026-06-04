package com.parking.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.parking.config.RateLimitProperties;
import io.github.bucket4j.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SYSTEM DESIGN — Rate Limiting Filter
 *
 * Uses Bucket4j in-process (per-instance) for simplicity.
 * For true distributed rate limiting across multiple instances,
 * replace with Bucket4j-Redis (LettuceBasedProxyManager) —
 * setup shown in comments below.
 *
 * Rules:
 *   General API  → 100 req/min per IP
 *   Booking API  → 10  req/min per IP (stricter: prevents slot hoarding)
 *
 * Response headers:
 *   X-RateLimit-Limit     — max tokens
 *   X-RateLimit-Remaining — tokens left
 *   Retry-After           — seconds to wait (on 429)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitProperties rateLimitProperties;
    private final ObjectMapper        objectMapper;

    // In-process bucket store (per IP + endpoint type)
    // For distributed: replace with Bucket4j-Redis ProxyManager
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest  request,
                                    HttpServletResponse response,
                                    FilterChain         chain)
            throws ServletException, IOException {

        String  clientIp  = extractClientIp(request);
        boolean isBooking = request.getRequestURI().contains("/allocate")
                         || request.getRequestURI().contains("/release");

        RateLimitProperties.LimitSpec spec = isBooking
                ? rateLimitProperties.getBooking()
                : rateLimitProperties.getApi();

        String bucketKey = clientIp + ":" + (isBooking ? "booking" : "api");

        Bucket bucket = buckets.computeIfAbsent(bucketKey, k ->
                Bucket.builder()
                      .addLimit(Bandwidth.classic(
                          spec.getCapacity(),
                          Refill.greedy(spec.getRefillPerMinute(), Duration.ofMinutes(1))))
                      .build());

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        response.addHeader("X-RateLimit-Limit",     String.valueOf(spec.getCapacity()));
        response.addHeader("X-RateLimit-Remaining", String.valueOf(probe.getRemainingTokens()));

        if (probe.isConsumed()) {
            chain.doFilter(request, response);
        } else {
            long retryAfter = probe.getNanosToWaitForRefill() / 1_000_000_000;
            response.addHeader("Retry-After", String.valueOf(retryAfter));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(Map.of(
                    "success",        false,
                    "message",        "Rate limit exceeded. Please slow down.",
                    "retryAfterSeconds", retryAfter
            )));
            log.warn("Rate limit exceeded — ip={} endpoint={}", clientIp,
                    request.getRequestURI());
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /*
     * ── Distributed Rate Limiting with Redis (production setup) ──
     *
     * Replace the in-process bucket store with:
     *
     * @Autowired
     * LettuceBasedProxyManager<byte[]> proxyManager;
     *
     * Bucket bucket = proxyManager.builder()
     *     .build(bucketKey.getBytes(), () ->
     *         BucketConfiguration.builder()
     *             .addLimit(Bandwidth.classic(capacity,
     *                 Refill.greedy(capacity, Duration.ofMinutes(1))))
     *             .build());
     *
     * This shares the counter across all service instances via Redis.
     */
}
