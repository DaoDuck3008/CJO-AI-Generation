package com.example.cjoagent.layer.infrastructure.config;

import java.sql.Timestamp;
import java.time.Clock;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;

@Configuration(proxyBeanMethods = false)
public class JourneyRuntimeObservability {
    @Bean
    HealthIndicator journeyElasticsearch(ProfileIndexPort index) {
        return () -> {
            try {
                index.checkAvailability();
                return Health.up().build();
            } catch (ProfileIndexPort.Unavailable ex) {
                return Health.down().build();
            }
        };
    }

    @Bean
    MeterBinder journeyRuntimeMeters(JdbcTemplate jdbc, Clock clock) {
        return registry -> {
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.queue.pending",
                    "SELECT COUNT(*) FROM journey_node_profile_status WHERE status='NOT_SENT'");
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.queue.overdue",
                    """
                    SELECT COUNT(*) FROM journey_node_profile_status t JOIN journey_runs r ON r.id=t.journey_run_id JOIN journeys j ON j.id=r.journey_id
                    WHERE t.status='NOT_SENT' AND t.due_at<? AND j.status='ACTIVE'
                    """,
                    clock);
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.queue.expired.leases",
                    """
                    SELECT COUNT(*) FROM journey_node_profile_status WHERE status='NOT_SENT' AND lease_until<?
                    """,
                    clock);
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.sends.unknown",
                    "SELECT COUNT(*) FROM send_operations WHERE state='UNKNOWN'");
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.enrollments.failed",
                    "SELECT COUNT(*) FROM journey_node_profile_status WHERE status='FAILED'");
        };
    }

    /** Đo hàng đợi theo đồng hồ ứng dụng, cùng nguồn với các mốc đã lưu. */
    private void gauge(
            io.micrometer.core.instrument.MeterRegistry registry,
            JdbcTemplate jdbc,
            String name,
            String sql,
            Clock clock) {
        Gauge.builder(
                        name,
                        jdbc,
                        store ->
                                store.queryForObject(
                                        sql, Long.class, Timestamp.from(clock.instant())))
                .register(registry);
    }

    private void gauge(
            io.micrometer.core.instrument.MeterRegistry registry,
            JdbcTemplate jdbc,
            String name,
            String sql) {
        Gauge.builder(name, jdbc, store -> store.queryForObject(sql, Long.class))
                .register(registry);
    }
}
