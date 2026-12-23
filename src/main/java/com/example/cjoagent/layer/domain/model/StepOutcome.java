package com.example.cjoagent.layer.domain.model;

/** Kết quả của một lần worker nhận bước, dùng để tổng hợp log. */
public enum StepOutcome {
    ADVANCED,
    WAITING,
    RETRYING,
    /** Lần gửi chưa rõ kết quả, đang chờ đối soát. */
    UNCONFIRMED,
    FAILED,
    /** Mất quyền xử lý, hoặc Journey đã dừng trong lúc chạy. */
    LOST_CLAIM
}
