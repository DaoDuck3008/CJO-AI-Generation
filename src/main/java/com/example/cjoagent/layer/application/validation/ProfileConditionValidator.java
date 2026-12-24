package com.example.cjoagent.layer.application.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import com.example.cjoagent.layer.domain.model.SegmentFilter.EncodedCondition;

public final class ProfileConditionValidator {
    private ProfileConditionValidator() {}

    /** Kiểm tra toán tử, số lượng và kiểu giá trị của từng điều kiện trước khi chuyển sang biểu diễn dùng trong ES. */
    public static List<EncodedCondition> encode(
            SegmentFilter expression, Map<Long, CdpField> fields) {
        return encode(expression, () -> fields);
    }

    public static List<EncodedCondition> encode(
            SegmentFilter expression, Supplier<Map<Long, CdpField>> fieldLookup) {
        if (expression == null
                || expression.mode() == null
                || expression.conditions() == null
                || expression.conditions().isEmpty()
                || expression.conditions().size() > 30) {
            throw new Invalid("expression", "Chọn cách khớp và nhập từ 1 đến 30 điều kiện.");
        }
        var fields = fieldLookup.get();
        var encoded = new ArrayList<EncodedCondition>();
        for (int i = 0; i < expression.conditions().size(); i++) {
            var condition = expression.conditions().get(i);
            var path = "conditions." + i;
            if (condition == null
                    || condition.operator() == null
                    || !fields.containsKey(condition.fieldId())) {
                throw new Invalid(path, "Chọn thuộc tính đang sử dụng và toán tử.");
            }
            var field = fields.get(condition.fieldId());
            var raw = condition.values() == null ? List.<String>of() : condition.values();
            var operator = condition.operator();
            switch (operator) {
                case EMPTY, NOT_EMPTY -> {
                    if (!raw.isEmpty()) {
                        throw new Invalid(path, "Toán tử này không nhận giá trị.");
                    }
                }
                case IN -> {
                    if (raw.isEmpty() || raw.size() > 100) {
                        throw new Invalid(path, "Nhập từ 1 đến 100 giá trị.");
                    }
                }
                default -> {
                    if (raw.size() != 1) {
                        throw new Invalid(path, "Nhập một giá trị.");
                    }
                }
            }
            switch (operator) {
                case GT, GTE, LT, LTE -> {
                    if (field.type() == CdpField.Type.TEXT
                            || field.type() == CdpField.Type.BOOLEAN) {
                        throw new Invalid(
                                path, "Chỉ dùng so sánh khoảng cho số, ngày hoặc ngày giờ.");
                    }
                }
                default -> {}
            }
            var values = new ArrayList<Object>();
            for (var value : raw) {
                if (value == null || value.isBlank()) {
                    throw new Invalid(path, "Giá trị không được để trống.");
                }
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
}
