package com.parking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Analytics Service — called by its own Kafka consumer group (async).
 * Completely independent from notification processing.
 * In production: push to InfluxDB / Elasticsearch / Prometheus.
 */
@Slf4j
@Service
public class AnalyticsService {

    public void recordBooking(Integer floorNumber, String vehicleType) {
        log.info("[Analytics] Booking recorded — floor={} type={}", floorNumber, vehicleType);
        // TODO: metricsRegistry.counter("bookings_total",
        //         "floor", String.valueOf(floorNumber),
        //         "type", vehicleType).increment();
    }

    public void updateOccupancyMetrics(Integer floorNumber) {
        log.debug("[Analytics] Updating occupancy — floor={}", floorNumber);
        // TODO: dashboardService.refresh(floorNumber);
    }
}
