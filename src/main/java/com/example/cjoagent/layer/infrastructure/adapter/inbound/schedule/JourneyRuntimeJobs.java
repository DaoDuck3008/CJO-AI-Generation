package com.example.cjoagent.layer.infrastructure.adapter.inbound.schedule;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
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
    private static final String SCAN_LOCK = "cjo:runtime:scheduler";
    private static final DefaultRedisScript<Long> RELEASE =
            new DefaultRedisScript<>(
                    "if redis.call('get',KEYS[1]) == ARGV[1] then return redis.call('del',KEYS[1])"
                            + " end return 0",
                    Long.class);
    private final StringRedisTemplate redis;
    private final JourneySchedulerService scheduler;
    private final JourneyWorkerService worker;

    /** Một instance lấy lượt quét lịch. MySQL vẫn kiểm tra cursor và dấu phát hành khi ghi. */
    @Scheduled(fixedDelayString = "${cjo.runtime.scheduler-delay:5s}")
    public void schedule() {
        var token = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(
                redis.opsForValue().setIfAbsent(SCAN_LOCK, token, Duration.ofSeconds(30)))) {
            return;
        }
        try {
            scheduler.scan();
        } finally {
            redis.execute(RELEASE, List.of(SCAN_LOCK), token);
        }
    }

    /** Hai instance có thể quét worker cùng lúc vì task được claim qua MySQL. */
    @Scheduled(fixedDelayString = "${cjo.runtime.worker-delay:1s}")
    public void execute() {
        worker.drain(25);
    }
}
