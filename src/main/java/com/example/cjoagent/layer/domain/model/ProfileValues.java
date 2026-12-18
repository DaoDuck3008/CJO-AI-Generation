package com.example.cjoagent.layer.domain.model;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ProfileValues {
    private ProfileValues() {}

    /** Chuẩn hóa mã ngoài bằng cách bỏ khoảng trắng hai đầu, giữ nguyên hoa thường và số 0 đầu. */
    public static String externalId(String raw) {
        var value = raw == null ? "" : raw.strip();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 255) {
            throw new Invalid("external_id", "Mã hồ sơ cần từ 1 đến 255 ký tự.");
        }
        return value;
    }

    public static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Sinh ID tài liệu ES ổn định từ mã ngoài đã chuẩn hóa. */
    public static String id(String externalId) {
        return hash(externalId.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Chuyển các thuộc tính có mặt sang bản cập nhật theo ID CDPField.
     * Bỏ qua trường vắng. Ô trống của trường tùy chọn tạo giá trị null để xóa khi gộp.
     */
    public static Map<String, Object> patch(Map<String, String> input, List<CdpField> fields) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (var field : fields) {
            if (!input.containsKey(field.code())) {
                continue;
            }
            String raw = input.get(field.code());
            if (raw == null || raw.isBlank()) {
                if (field.required()) {
                    throw required(field);
                }
                values.put(Long.toString(field.id()), null);
            } else {
                values.put(Long.toString(field.id()), encode(field, raw));
            }
        }
        return values;
    }

    /** Kiểm tra tập thuộc tính sau khi gộp còn đủ các trường phải có. */
    public static void requireFields(Map<String, Object> values, List<CdpField> fields) {
        for (var field : fields) {
            if (field.required() && !values.containsKey(Long.toString(field.id()))) {
                throw required(field);
            }
        }
    }

    private static Invalid required(CdpField field) {
        return new Invalid(field.code(), "Thiếu giá trị bắt buộc cho " + field.label() + ".");
    }

    /** Đổi chuỗi nhập sang kiểu ES, gồm ngày theo epoch day, thời điểm theo epoch millis và số thập phân đã nhân hệ số. */
    public static Object encode(CdpField field, String raw) {
        var value = raw.strip();
        try {
            return switch (field.type()) {
                case TEXT -> {
                    if (raw.getBytes(StandardCharsets.UTF_8).length > 32766) {
                        throw new IllegalArgumentException();
                    }
                    yield raw;
                }
                case INTEGER -> {
                    if (!value.matches("[+-]?[0-9]+")) {
                        throw new IllegalArgumentException();
                    }
                    yield Long.parseLong(value);
                }
                case DECIMAL -> {
                    if (!value.matches("[+-]?[0-9]+(\\.[0-9]{1,6})?")) {
                        throw new IllegalArgumentException();
                    }
                    var decimal = new BigDecimal(value);
                    if (decimal.precision() > 18) {
                        throw new IllegalArgumentException();
                    }
                    yield decimal.movePointRight(6).longValueExact();
                }
                case BOOLEAN ->
                        switch (value) {
                            case "true" -> true;
                            case "false" -> false;
                            default -> throw new IllegalArgumentException();
                        };
                case DATE -> {
                    if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                        throw new IllegalArgumentException();
                    }
                    yield LocalDate.parse(value).toEpochDay();
                }
                case DATETIME -> {
                    var instant = dateTime(value);
                    if (instant.getNano() % 1_000_000 != 0) {
                        throw new IllegalArgumentException();
                    }
                    yield instant.toEpochMilli();
                }
            };
        } catch (RuntimeException ex) {
            throw new Invalid(
                    field.code(),
                    "Giá trị không hợp lệ cho " + field.label() + " (" + field.type() + ").");
        }
    }

    private static Instant dateTime(String value) {
        int zoneStart = value.indexOf('[');
        if (zoneStart < 0) {
            return OffsetDateTime.parse(value).toInstant();
        }
        if (!value.endsWith("]")) {
            throw new IllegalArgumentException();
        }

        var zone = ZoneId.of(value.substring(zoneStart + 1, value.length() - 1));
        var dateTime = value.substring(0, zoneStart);
        try {
            var offsetDateTime = OffsetDateTime.parse(dateTime);
            if (!zone.getRules()
                    .isValidOffset(offsetDateTime.toLocalDateTime(), offsetDateTime.getOffset())) {
                throw new IllegalArgumentException();
            }
            return offsetDateTime.toInstant();
        } catch (DateTimeParseException ex) {
            var localDateTime = LocalDateTime.parse(dateTime);
            var offsets = zone.getRules().getValidOffsets(localDateTime);
            if (offsets.size() != 1) {
                throw new IllegalArgumentException();
            }
            return localDateTime.toInstant(offsets.getFirst());
        }
    }

    /** Chuyển giá trị của ES về kiểu trả qua API, dùng chuỗi cho số cần giữ chính xác. */
    public static Object decode(CdpField.Type type, Object value) {
        return switch (type) {
            case TEXT, BOOLEAN -> value;
            case INTEGER -> value.toString();
            case DECIMAL ->
                    BigDecimal.valueOf(((Number) value).longValue(), 6)
                            .stripTrailingZeros()
                            .toPlainString();
            case DATE -> LocalDate.ofEpochDay(((Number) value).longValue()).toString();
            case DATETIME -> Instant.ofEpochMilli(((Number) value).longValue()).toString();
        };
    }

    public static class Invalid extends RuntimeException {
        private final String field;

        public Invalid(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }
}
