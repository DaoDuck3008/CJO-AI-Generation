package com.example.cjoagent.layer.application.port.outbound;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.SegmentFilter;

public interface ProfileIndexPort {
    void checkAvailability();

    void ensureMapping(List<CdpField> fields);

    Optional<Document> find(String id);

    /** Đọc nhiều hồ sơ một lượt. Hồ sơ không còn thì vắng trong kết quả. */
    List<Document> findAll(Collection<String> ids);

    boolean write(Document document, Document previous);

    boolean delete(Document previous);

    void verifyVisible(String id, String operation);

    List<Document> list(String after, int size);

    List<Document> search(
            String text,
            ContactFilter contact,
            Sort sort,
            List<CdpField> fields,
            String after,
            int size);

    List<Document> match(
            SegmentFilter.Mode mode,
            List<SegmentFilter.EncodedCondition> conditions,
            String after,
            int size);

    record Filter(SegmentFilter.Mode mode, List<SegmentFilter.EncodedCondition> conditions) {}

    record SearchResult(List<Document> documents, long total) {}

    /** Tìm như {@link #search} kèm điều kiện thuộc tính tùy chọn, trả cả tổng số khớp. */
    SearchResult find(
            String text,
            ContactFilter contact,
            Sort sort,
            Filter attributes,
            List<CdpField> fields,
            String after,
            int size);

    SearchResult matchAny(List<Filter> filters, String after, int size);

    /** Duyệt ID đối tượng từ một PIT, phát từng trang cho bên ghi danh. */
    void scanAudience(
            List<Filter> filters, int size, java.util.function.Consumer<List<String>> page);

    record Document(
            String id,
            String externalId,
            Map<String, Object> attributes,
            String operation,
            long sequence,
            long primaryTerm) {}

    enum ContactFilter {
        ALL,
        HAS_EMAIL,
        HAS_PHONE,
        NO_CONTACT
    }

    enum Sort {
        EXTERNAL_ASC,
        EXTERNAL_DESC
    }

    class Unavailable extends RuntimeException {
        public Unavailable(String message) {
            super(message);
        }

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
