package com.example.cjoagent.layer.application.service;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TreeSet;

import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.*;

@Service
public class JourneySchedulePreviewService {
    public record Occurrence(String utcIso, String offset) {}

    /** Tính các kỳ từ mốc neo theo giờ địa phương, gộp theo thời điểm UTC. */
    public List<Occurrence> nextOccurrences(
            JourneyNodeConfig starter, String timeZone, Instant from, int limit) {
        if (timeZone == null || !ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw JourneyRequestException.invalid("timeZone", "Chọn múi giờ IANA hợp lệ.");
        }
        if (limit < 1 || limit > 50) {
            throw JourneyRequestException.invalid("limit", "Chọn từ 1 đến 50 kỳ.");
        }
        var zone = ZoneId.of(timeZone);
        var instants = new TreeSet<Instant>();
        if (starter instanceof Scheduled scheduled && scheduled.startAt() != null) {
            if (!scheduled.startAt().isBefore(from)) {
                instants.add(scheduled.startAt());
            }
        } else if (starter instanceof Recurring recurring
                && recurring.schedules() != null
                && !recurring.schedules().isEmpty()
                && recurring.schedules().size() <= 100) {
            for (var schedule : recurring.schedules()) {
                if (schedule == null
                        || schedule.startAt() == null
                        || schedule.frequency() == null) {
                    throw JourneyRequestException.invalid("starter", "Hoàn thiện từng lịch lặp.");
                }
                if (recurring.endAt() != null && !recurring.endAt().isAfter(schedule.startAt())) {
                    throw JourneyRequestException.invalid(
                            "starter", "Ngày kết thúc phải sau ngày bắt đầu.");
                }
                addOccurrences(instants, schedule, zone, from, recurring.endAt(), limit);
            }
        } else {
            throw JourneyRequestException.invalid("starter", "Hoàn thiện cấu hình lịch.");
        }
        return instants.stream()
                .limit(limit)
                .map(
                        value ->
                                new Occurrence(
                                        value.toString(), zone.getRules().getOffset(value).getId()))
                .toList();
    }

    private void addOccurrences(
            TreeSet<Instant> result,
            Schedule schedule,
            ZoneId zone,
            Instant from,
            Instant end,
            int limit) {
        var anchor = LocalDateTime.ofInstant(schedule.startAt(), zone);
        var firstDate = LocalDateTime.ofInstant(from, zone).toLocalDate();
        long distance =
                switch (schedule.frequency()) {
                    case DAILY -> ChronoUnit.DAYS.between(anchor.toLocalDate(), firstDate);
                    case WEEKLY -> ChronoUnit.WEEKS.between(anchor.toLocalDate(), firstDate);
                    case MONTHLY ->
                            ChronoUnit.MONTHS.between(
                                    YearMonth.from(anchor), YearMonth.from(firstDate));
                };
        long index = Math.max(0, distance - 1);
        for (int accepted = 0; accepted < limit; index++) {
            var local =
                    switch (schedule.frequency()) {
                        case DAILY -> anchor.plusDays(index);
                        case WEEKLY -> anchor.plusWeeks(index);
                        case MONTHLY -> anchor.plusMonths(index);
                    };
            // Kỳ đầu giữ offset mà người dùng đã chọn khi nhập giờ trùng.
            var instant = index == 0 ? schedule.startAt() : local.atZone(zone).toInstant();
            if (end != null && instant.isAfter(end)) {
                break;
            }
            if (!instant.isBefore(from)) {
                result.add(instant);
                accepted++;
            }
        }
    }
}
