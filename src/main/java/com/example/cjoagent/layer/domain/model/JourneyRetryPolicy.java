package com.example.cjoagent.layer.domain.model;

import java.time.Duration;
import java.util.List;

/** Khoảng tối thiểu trước khi bước lỗi tạm thời đủ điều kiện thử lại. */
public record JourneyRetryPolicy(List<Duration> delays) {
    public JourneyRetryPolicy {
        delays = List.copyOf(delays);
        if (delays.isEmpty()
                || delays.stream().anyMatch(delay -> delay.isZero() || delay.isNegative())) {
            throw new IllegalArgumentException("Khoảng thử lại phải dương.");
        }
    }
}
