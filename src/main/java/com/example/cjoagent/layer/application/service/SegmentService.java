package com.example.cjoagent.layer.application.service;

import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import com.example.cjoagent.layer.domain.model.SegmentFilter.EncodedCondition;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SegmentService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ProfileService profiles;

    public record Segment(long id, String name, SegmentFilter expression) {}
    public record Draft(String name, SegmentFilter expression) {}

    /** Đọc các Segment cùng biểu thức lọc đã lưu trong MySQL. */
    public List<Segment> list() {
        return jdbc.query("SELECT id, name, expression FROM segments ORDER BY id DESC", this::read);
    }

    /** Đọc biểu thức Segment theo ID và báo không tìm thấy nếu bản ghi vắng. */
    public Segment get(long id) {
        return jdbc.query("SELECT id, name, expression FROM segments WHERE id=?", this::read, id)
                .stream().findFirst().orElseThrow(NotFound::new);
    }

    /** Kiểm tra biểu thức rồi lưu điều kiện theo ID thuộc tính để tên hiển thị có thể đổi. */
    @Transactional
    public Segment save(Long id, Draft draft) {
        if (draft.name() == null || draft.name().isBlank() || draft.name().strip().length() > 160) {
            throw new Invalid("name", "Tên Segment cần từ 1 đến 160 ký tự.");
        }
        encode(draft.expression());
        var name = draft.name().strip();
        var expression = json(draft.expression());
        if (id != null) {
            get(id);
            jdbc.update("UPDATE segments SET name=?, expression=? WHERE id=?", name, expression, id);
            return new Segment(id, name, draft.expression());
        }
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO segments(name, expression) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, name);
            statement.setString(2, expression);
            return statement;
        }, keys);
        return new Segment(Objects.requireNonNull(keys.getKey()).longValue(), name, draft.expression());
    }

    /** Chạy bộ lọc thử trong Elasticsearch và trả kết quả theo cursor, kể cả với biểu thức chưa lưu. */
    public ProfileService.Page preview(SegmentFilter expression, String after, int limit) {
        if (after != null && !after.matches("[0-9a-f]{64}")) throw new Invalid("after", "Cursor không hợp lệ.");
        if (limit < 1 || limit > 100) throw new Invalid("limit", "Kích thước trang phải từ 1 đến 100.");
        var conditions = encode(expression);
        return profiles.match(expression.mode(), conditions, after, limit);
    }

    /** Kiểm tra toán tử, số lượng và kiểu giá trị của từng điều kiện trước khi chuyển sang biểu diễn dùng trong ES. */
    private List<EncodedCondition> encode(SegmentFilter expression) {
        if (expression == null || expression.mode() == null || expression.conditions() == null
                || expression.conditions().isEmpty() || expression.conditions().size() > 30) {
            throw new Invalid("expression", "Chọn cách khớp và nhập từ 1 đến 30 điều kiện.");
        }
        var fields = profiles.fields().stream().collect(Collectors.toMap(CdpField::id, field -> field));
        var encoded = new ArrayList<EncodedCondition>();
        for (int i = 0; i < expression.conditions().size(); i++) {
            var condition = expression.conditions().get(i);
            var path = "conditions." + i;
            if (condition == null || condition.operator() == null || !fields.containsKey(condition.fieldId())) {
                throw new Invalid(path, "Chọn thuộc tính đang sử dụng và toán tử.");
            }
            var field = fields.get(condition.fieldId());
            var raw = condition.values() == null ? List.<String>of() : condition.values();
            var operator = condition.operator();
            switch (operator) {
                case EMPTY, NOT_EMPTY -> {
                    if (!raw.isEmpty()) throw new Invalid(path, "Toán tử này không nhận giá trị.");
                }
                case IN -> {
                    if (raw.isEmpty() || raw.size() > 100) throw new Invalid(path, "Nhập từ 1 đến 100 giá trị.");
                }
                default -> {
                    if (raw.size() != 1) throw new Invalid(path, "Nhập một giá trị.");
                }
            }
            switch (operator) {
                case GT, GTE, LT, LTE -> {
                    if (field.type() == CdpField.Type.TEXT || field.type() == CdpField.Type.BOOLEAN) {
                        throw new Invalid(path, "Chỉ dùng so sánh khoảng cho số, ngày hoặc ngày giờ.");
                    }
                }
                default -> { }
            }
            var values = new ArrayList<Object>();
            for (var value : raw) {
                if (value == null || value.isBlank()) throw new Invalid(path, "Giá trị không được để trống.");
                try {
                    values.add(ProfileValues.encode(field, value));
                } catch (Invalid ex) {
                    throw new Invalid(path, ex.getMessage());
                }
            }
            encoded.add(new EncodedCondition(field.id(), operator, List.copyOf(values)));
        }
        return List.copyOf(encoded);
    }

    private Segment read(ResultSet rs, int row) throws SQLException {
        try {
            return new Segment(rs.getLong("id"), rs.getString("name"),
                    mapper.readValue(rs.getString("expression"), SegmentFilter.class));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không đọc được bộ lọc Segment.", ex);
        }
    }

    private String json(SegmentFilter expression) {
        try {
            return mapper.writeValueAsString(expression);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không lưu được bộ lọc Segment.", ex);
        }
    }

    public static final class NotFound extends RuntimeException {
        public NotFound() {
            super("Không tìm thấy Segment.");
        }
    }
}
