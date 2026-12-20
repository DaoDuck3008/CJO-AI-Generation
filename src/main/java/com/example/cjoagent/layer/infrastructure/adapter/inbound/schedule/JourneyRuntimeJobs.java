package com.example.cjoagent.layer.infrastructure.adapter.inbound.schedule;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.service.JourneySchedulerService;
import com.example.cjoagent.layer.application.service.JourneyWorkerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(name = "cjo.runtime.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class JourneyRuntimeJobs {
    private final StringRedisTemplate redis;
    private final JourneySchedulerService scheduler;
    private final JourneyWorkerService worker;
    private final com.example.cjoagent.layer.application.service.JourneyManualExecutionService
            manual;

    /** Lấy thao tác người vận hành mà không thay đổi nhịp quét kỳ định kỳ. */
    @Scheduled(fixedDelayString = "${cjo.runtime.manual-worker-delay:1s}")
    public void manual() {
        manual.processNext();
    }

    /** Một lượt quét chung, xét các kỳ mới trước khi tiến bước cho khách đã ghi danh. */
    @Scheduled(cron = "${cjo.runtime.cron:0 0 * * * *}", zone = "UTC")
    public void schedule() {
        var hour = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        var key = "cjo:runtime:hour:" + hour;
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, "1", Duration.ofHours(1)))) {
            return;
        }
        scheduler.scan();
        worker.drain();
    }
}
