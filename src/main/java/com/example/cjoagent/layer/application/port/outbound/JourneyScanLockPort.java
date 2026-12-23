package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

/** Khóa mở kỳ theo từng Journey giữa các instance. Ràng buộc MySQL vẫn là lớp chống trùng cuối. */
public interface JourneyScanLockPort {
    /** Trả token khi giữ được khóa, rỗng khi instance khác đang mở kỳ của Journey này. */
    Optional<String> tryLock(UUID journey);

    /** Chỉ nhả khóa khi token còn khớp. */
    void unlock(UUID journey, String token);
}
