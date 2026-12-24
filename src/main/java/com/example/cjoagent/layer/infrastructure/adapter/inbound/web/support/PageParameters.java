package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageQuery.Direction;

public final class PageParameters {
    private PageParameters() {}

    /** Chuẩn hóa tham số chung của các trang danh sách quản trị. */
    public static PageQuery parse(String q, int page, int pageSize, Direction direction) {
        if (page < 1) {
            throw JourneyRequestException.invalid("page", "Số trang phải từ 1 trở lên.");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw JourneyRequestException.invalid(
                    "pageSize", "Kích thước trang phải từ 1 đến 100.");
        }
        var text = q.strip();
        if (text.length() > 255) {
            throw JourneyRequestException.invalid("q", "Từ khóa tối đa 255 ký tự.");
        }
        return new PageQuery(text, page, pageSize, direction);
    }
}
