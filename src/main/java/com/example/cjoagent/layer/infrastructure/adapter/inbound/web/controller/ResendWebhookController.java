package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.io.IOException;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.service.ResendWebhookService;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Nhận webhook Resend. Mã 5xx khiến Resend gửi lại, mã 2xx kết thúc sự kiện. */
@Slf4j
@RestController
@RequiredArgsConstructor
public class ResendWebhookController {
    private static final int MAX_BODY = 256 * 1024;

    private final ResendWebhookService webhook;

    /** Đọc thẳng nội dung gốc và chặn body quá lớn trước khi tính chữ ký. */
    @PostMapping("/webhooks/resend")
    public ResponseEntity<Void> receive(
            @RequestHeader(name = "svix-id", required = false) String id,
            @RequestHeader(name = "svix-timestamp", required = false) String timestamp,
            @RequestHeader(name = "svix-signature", required = false) String signatures,
            HttpServletRequest request)
            throws IOException {
        var body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        try {
            var status =
                    switch (webhook.receive(id, timestamp, signatures, body)) {
                        case DONE -> HttpStatus.NO_CONTENT;
                        case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
                        case MALFORMED -> HttpStatus.BAD_REQUEST;
                    };
            if (status == HttpStatus.UNAUTHORIZED) {
                log.warn("Resend webhook rejected: invalid signature or timestamp.");
            }
            return ResponseEntity.status(status).build();
        } catch (DataAccessException | TransactionException ex) {
            log.error("Resend webhook not recorded.", ex);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }
}
