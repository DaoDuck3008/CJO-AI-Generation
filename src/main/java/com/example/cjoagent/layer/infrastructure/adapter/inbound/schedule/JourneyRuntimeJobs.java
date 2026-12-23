package com.example.cjoagent.layer.infrastructure.adapter.inbound.schedule;

import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.service.JourneyManualExecutionService;
import com.example.cjoagent.layer.application.service.JourneySchedulerService;
import com.example.cjoagent.layer.application.service.JourneyWorkerService;

import lombok.RequiredArgsConstructor;

@Component
@ConditionalOnProperty(name = "cjo.runtime.enabled", havingValue = "true")
@RequiredArgsConstructor
public class JourneyRuntimeJobs {
    private final JourneySchedulerService scheduler;
    private final JourneyWorkerService worker;
    private final JourneyManualExecutionService manual;

    /** Lấy thao tác người vận hành mà không thay đổi nhịp quét kỳ định kỳ. */
    @Scheduled(fixedDelayString = "${cjo.runtime.manual-worker-delay:1s}")
    public void manual() {
        try (var ignored = traced("manual")) {
            manual.processNext();
        }
    }

    /** Mở các kỳ đến hạn. Mọi instance cùng quét, khóa theo Journey chọn instance mở kỳ. */
    @Scheduled(cron = "${cjo.runtime.cron:0 * * * * *}", zone = "UTC")
    public void schedule() {
        try (var ignored = traced("scan")) {
            scheduler.scan();
        }
    }

    /** Xử lý bước đến hạn. Các instance chạy song song và chia việc qua MySQL. */
    @Scheduled(fixedDelayString = "${cjo.runtime.worker-delay:5s}")
    public void work() {
        try (var ignored = traced("work")) {
            worker.drain();
        }
    }

    /** Lớp dự phòng cho bước kế bị thiếu, đọc lịch sử nên chạy thưa hơn lượt quét kỳ. */
    @Scheduled(cron = "${cjo.runtime.recovery-cron:0 20 * * * *}", zone = "UTC")
    public void recover() {
        try (var ignored = traced("recover")) {
            scheduler.recover();
        }
    }

    /** Ngừng nhận bước mới trước khi scheduler chờ bước đang chạy hoàn tất. */
    @EventListener(ContextClosedEvent.class)
    public void stop() {
        worker.stop();
    }

    /** Gắn mã lượt vào cột requestId để lọc được toàn bộ log của cùng một lượt. */
    private static MDC.MDCCloseable traced(String job) {
        return MDC.putCloseable(
                "requestId", job + "-" + UUID.randomUUID().toString().substring(0, 8));
    }
}
