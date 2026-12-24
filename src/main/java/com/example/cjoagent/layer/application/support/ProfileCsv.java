package com.example.cjoagent.layer.application.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;

import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;

public final class ProfileCsv {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int MAX_ROWS = 10_000;

    private ProfileCsv() {}

    /**
     * Đọc CSV UTF-8 theo RFC 4180, giữ lỗi theo số dòng để người dùng sửa.
     * Đếm mã ngoài trên toàn tệp để mọi dòng có mã trùng đều được đánh dấu.
     */
    public static Parsed parse(byte[] bytes, List<CdpField> fields) {
        if (bytes.length > MAX_BYTES) {
            throw invalid("Tệp CSV vượt giới hạn 5 MiB.");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            throw invalid("CSV phải dùng UTF-8.");
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }

        try (var parser = CSVFormat.RFC4180.parse(new java.io.StringReader(text))) {
            var records = parser.iterator();
            if (!records.hasNext()) {
                throw invalid("CSV thiếu tiêu đề.");
            }
            var header = records.next().stream().map(String::strip).toList();
            if (header.contains("") || new HashSet<>(header).size() != header.size()) {
                throw invalid("Tên cột phải có giá trị và duy nhất.");
            }
            var idAt = header.indexOf("external_id");
            if (idAt < 0) {
                throw invalid("CSV bắt buộc có cột external_id.");
            }
            var mapped = fields.stream().filter(field -> header.contains(field.code())).toList();
            var codes = new HashSet<>(mapped.stream().map(CdpField::code).toList());
            codes.add("external_id");
            var ignored = header.stream().filter(code -> !codes.contains(code)).toList();
            var occurrences = new HashMap<String, Integer>();
            List<Row> rows = new ArrayList<>();
            while (records.hasNext()) {
                var record = records.next();
                if (rows.size() >= MAX_ROWS) {
                    throw invalid("CSV vượt giới hạn 10.000 dòng.");
                }
                int number = (int) record.getRecordNumber();
                String externalId = null;
                Map<String, Object> patch = Map.of();
                String error = null;
                try {
                    externalId =
                            ProfileValues.externalId(
                                    idAt < record.size() ? record.get(idAt) : null);
                    occurrences.merge(externalId, 1, Integer::sum);
                    if (record.size() != header.size()) {
                        throw invalid("Số ô khác số cột trong tiêu đề.");
                    }
                    var raw = new LinkedHashMap<String, String>();
                    mapped.forEach(
                            field ->
                                    raw.put(
                                            field.code(),
                                            record.get(header.indexOf(field.code()))));
                    patch = ProfileValues.patch(raw, mapped);
                } catch (Invalid ex) {
                    error = ex.getMessage();
                }
                rows.add(new Row(number, externalId, patch, error));
            }
            if (rows.isEmpty()) {
                throw invalid("CSV thiếu dòng dữ liệu.");
            }
            var deduplicated =
                    rows.stream()
                            .map(
                                    row ->
                                            occurrences.getOrDefault(row.externalId(), 0) > 1
                                                    ? new Row(
                                                            row.number(),
                                                            row.externalId(),
                                                            Map.of(),
                                                            "external_id bị trùng trong tệp.")
                                                    : row)
                            .toList();
            return new Parsed(mapped, ignored, deduplicated);
        } catch (UncheckedIOException | IOException ex) {
            throw invalid("CSV có cấu trúc không hợp lệ.");
        }
    }

    private static Invalid invalid(String message) {
        return new Invalid("file", message);
    }

    public record Parsed(List<CdpField> mapped, List<String> ignored, List<Row> rows) {}

    public record Row(int number, String externalId, Map<String, Object> patch, String error) {
        public String profileId() {
            return externalId == null ? null : ProfileValues.id(externalId);
        }
    }
}
