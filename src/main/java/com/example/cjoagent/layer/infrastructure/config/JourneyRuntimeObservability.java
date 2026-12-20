package com.example.cjoagent.layer.infrastructure.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;

@Configuration(proxyBeanMethods = false)
public class JourneyRuntimeObservability {
    @Bean
    HealthIndicator journeyElasticsearch(ProfileIndex index) {
        return () -> {
            try {
                index.checkAvailability();
                return Health.up().build();
            } catch (ProfileIndex.Unavailable ex) {
                return Health.down().build();
            }
        };
    }

    @Bean
    MeterBinder journeyRuntimeMeters(JdbcTemplate jdbc) {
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
                    WHERE t.status='NOT_SENT' AND t.due_at<CURRENT_TIMESTAMP(6) AND j.status='ACTIVE'
                    """);
            gauge(
                    registry,
                    jdbc,
                    "cjo.journey.queue.expired.leases",
                    """
                    SELECT COUNT(*) FROM journey_node_profile_status WHERE status='NOT_SENT' AND lease_until<CURRENT_TIMESTAMP(6)
                    """);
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

    private void gauge(
            io.micrometer.core.instrument.MeterRegistry registry,
            JdbcTemplate jdbc,
            String name,
            String sql) {
        Gauge.builder(name, jdbc, store -> store.queryForObject(sql, Long.class))
                .register(registry);
    }
}
