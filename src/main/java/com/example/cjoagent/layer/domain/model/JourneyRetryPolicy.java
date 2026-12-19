package com.example.cjoagent.layer.domain.model;

import java.time.Duration;
import java.util.List;

/** Chính sách thử lại dùng chung cho lỗi đọc hồ sơ và lỗi gửi tạm thời. */
public record JourneyRetryPolicy(List<Duration> delays, Duration sendInterval) {
    public JourneyRetryPolicy {
        delays = List.copyOf(delays);
        if (delays.isEmpty()
                || delays.stream().anyMatch(delay -> delay.isZero() || delay.isNegative())
                || sendInterval.isNegative()
                || sendInterval.isZero()) {
            throw new IllegalArgumentException("Khoảng thử lại và khoảng cấp lượt gửi phải dương.");
        }
    }
}
