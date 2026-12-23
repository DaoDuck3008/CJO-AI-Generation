package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort;
import com.example.cjoagent.layer.domain.model.TrackingLink.Kind;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Nhận tín hiệu mở thư và bấm nút từ email của khách. Log không chứa token. */
@Slf4j
@RestController
@RequiredArgsConstructor
public class EmailTrackingController {
    private static final byte[] PIXEL =
            Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7");
    private static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

    private final JourneySendRepositoryPort sending;
    private final Clock clock;

    /** Luôn trả ảnh để thư hiển thị bình thường, kể cả khi token sai hoặc chưa ghi được. */
    @GetMapping("/o/{token}")
    public ResponseEntity<byte[]> view(@PathVariable String token, HttpMethod method) {
        if (method == HttpMethod.GET) {
            try {
                sending.track(token, Kind.VIEW, clock.instant());
            } catch (DataAccessException | TransactionException ex) {
                log.error("Email view event not recorded.", ex);
            }
        }
        return respond(HttpStatus.OK).contentType(MediaType.IMAGE_GIF).body(PIXEL);
    }

    /** Ghi lần bấm rồi đưa khách tới trang đích, hoặc hiện trang xác nhận khi nút không có đích. */
    @GetMapping("/t/{token}")
    public ResponseEntity<String> click(@PathVariable String token, HttpMethod method) {
        // Spring chuyển HEAD vào mapping GET. Yêu cầu này không phải khách bấm nút.
        if (method != HttpMethod.GET) {
            return respond(HttpStatus.OK).build();
        }
        try {
            var link = sending.track(token, Kind.CLICK, clock.instant());
            if (link.isEmpty()) {
                return page(HttpStatus.NOT_FOUND, "Liên kết không tồn tại", "");
            }
            var target = link.get().targetUrl();
            return target == null
                    ? page(HttpStatus.OK, "Đã xác nhận", "Cảm ơn bạn. Bạn có thể đóng trang này.")
                    : respond(HttpStatus.FOUND).location(URI.create(target)).build();
        } catch (DataAccessException | TransactionException ex) {
            log.error("Email click event not recorded.", ex);
            return page(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Chưa mở được liên kết",
                    "Vui lòng thử lại sau ít phút.");
        }
    }

    private static ResponseEntity.BodyBuilder respond(HttpStatus status) {
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .header("X-Content-Type-Options", "nosniff");
    }

    private static ResponseEntity<String> page(HttpStatus status, String title, String detail) {
        return respond(status)
                .contentType(HTML)
                .header(
                        "Content-Security-Policy",
                        "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'")
                .body(
                        """
                        <!doctype html>
                        <html lang="vi">
                        <head>
                        <meta charset="utf-8">
                        <meta name="viewport" content="width=device-width, initial-scale=1">
                        <meta name="robots" content="noindex">
                        <title>%1$s</title>
                        <style>body{font:16px/1.5 system-ui,sans-serif;margin:20vh auto 0;max-width:28rem;padding:0 1rem;text-align:center}</style>
                        </head>
                        <body><h1>%1$s</h1><p>%2$s</p></body>
                        </html>
                        """
                                .formatted(title, detail));
    }
}
