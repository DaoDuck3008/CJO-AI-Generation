package com.example.cjoagent.layer.domain.model;

/** Ảnh hoặc nút theo dõi của một lần gửi. Nút không có trang đích dùng trang xác nhận của CJO. */
public record TrackingLink(Kind kind, String token, String targetUrl) {
    public enum Kind {
        VIEW,
        CLICK
    }
}
