package com.example.cjoagent.layer.application.service;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.exception.JourneyRequestException.Kind;

@Service
public class JourneyTimeService {
    public record ResolvedTime(Instant instant, String offset) {}

    /**
     * Đổi giờ trên đồng hồ địa phương sang UTC và yêu cầu offset khi giờ bị lặp.
     */
    public ResolvedTime resolveLocalTime(String timeZone, String localDateTime, String offset) {
        if (timeZone == null || !ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw JourneyRequestException.invalid("timeZone", "Chọn múi giờ IANA hợp lệ.");
        }
        LocalDateTime local;
        try {
            local = LocalDateTime.parse(localDateTime == null ? "" : localDateTime);
        } catch (DateTimeException ex) {
            throw JourneyRequestException.invalid(
                    "localDateTime", "Nhập ngày giờ địa phương theo ISO 8601.");
        }
        var offsets = ZoneId.of(timeZone).getRules().getValidOffsets(local);
        if (offsets.isEmpty()) {
            throw new JourneyRequestException(
                    Kind.UNPROCESSABLE,
                    "LOCAL_TIME_NOT_FOUND",
                    "Giờ này không tồn tại tại múi giờ đã chọn.",
                    Map.of("field", "localDateTime"));
        }
        if (offset == null && offsets.size() > 1) {
            throw new JourneyRequestException(
                    Kind.UNPROCESSABLE,
                    "LOCAL_TIME_AMBIGUOUS",
                    "Giờ này xảy ra hai lần. Vui lòng chọn độ lệch UTC.",
                    Map.of(
                            "field",
                            "offset",
                            "availableOffsets",
                            offsets.stream().map(ZoneOffset::getId).toList()));
        }
        ZoneOffset selected;
        try {
            selected = offset == null ? offsets.getFirst() : ZoneOffset.of(offset);
        } catch (DateTimeException ex) {
            throw JourneyRequestException.invalid("offset", "Độ lệch UTC không hợp lệ.");
        }
        if (!offsets.contains(selected)) {
            throw JourneyRequestException.invalid(
                    "offset", "Độ lệch UTC không hợp lệ cho giờ và múi giờ đã chọn.");
        }
        return new ResolvedTime(local.toInstant(selected), selected.getId());
    }
}
