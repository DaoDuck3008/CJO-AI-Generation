package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.example.cjoagent.layer.application.port.inbound.CjoDraftUseCase.DraftException;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase.ErrorReason;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase.PromptException;
import com.example.cjoagent.layer.application.port.outbound.ProfileImports;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;
import com.example.cjoagent.layer.application.service.JourneyRequestException;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    /**
     * Chuyển lỗi nghiệp vụ đã biết thành HTTP status, mã lỗi và thông tin trường
     * tương ứng.
     */
    @ExceptionHandler({
        DraftException.class,
        PromptException.class,
        Invalid.class,
        ProfileService.Conflict.class,
        ProfileImports.DuplicateField.class,
        ProfileImports.Missing.class,
        ProfileIndex.Unavailable.class,
        SegmentService.NotFound.class,
        QueueUnavailable.class,
        MultipartException.class
    })
    public ResponseEntity<Object> domain(Exception ex, WebRequest request) {
        HttpStatus status;
        String code;
        String detail = ex.getMessage();
        HttpHeaders headers = new HttpHeaders();
        if (ex instanceof DraftException draft) {
            status =
                    switch (draft.reason()) {
                        case NOT_FOUND -> HttpStatus.NOT_FOUND;
                        case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
                        case NOT_CONFIRMABLE -> HttpStatus.CONFLICT;
                    };
            code = "DRAFT_" + draft.reason().name();
        } else if (ex instanceof PromptException prompt) {
            status =
                    prompt.reason() == ErrorReason.NOT_FOUND
                            ? HttpStatus.NOT_FOUND
                            : HttpStatus.CONFLICT;
            code = "PROMPT_" + prompt.reason().name();
        } else if (ex instanceof Invalid) {
            status = HttpStatus.BAD_REQUEST;
            code = "INVALID_PROFILE_INPUT";
        } else if (ex instanceof ProfileImports.DuplicateField) {
            status = HttpStatus.CONFLICT;
            code = "DUPLICATE_FIELD";
            detail = "Mã thuộc tính đã được sử dụng.";
        } else if (ex instanceof ProfileImports.Missing) {
            status = HttpStatus.NOT_FOUND;
            code = "PROFILE_RESOURCE_NOT_FOUND";
            detail = "Không tìm thấy hồ sơ hoặc đợt nhập.";
        } else if (ex instanceof SegmentService.NotFound) {
            status = HttpStatus.NOT_FOUND;
            code = "SEGMENT_NOT_FOUND";
        } else if (ex instanceof ProfileService.Conflict) {
            status = HttpStatus.CONFLICT;
            code = "PROFILE_CONFLICT";
        } else if (ex instanceof QueueUnavailable queue) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            code = "DRAFT_QUEUE_UNAVAILABLE";
            headers.setLocation(queue.location);
        } else if (ex instanceof MultipartException) {
            status = HttpStatus.BAD_REQUEST;
            code = "INVALID_MULTIPART";
            detail = "Yêu cầu tải tệp không hợp lệ.";
        } else {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            code = "PROFILE_SERVICE_UNAVAILABLE";
        }
        var problem =
                detail == null
                        ? ProblemDetail.forStatus(status)
                        : ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        if (ex instanceof Invalid invalid) {
            problem.setProperty("field", invalid.field());
        }
        if (ex instanceof ProfileImports.DuplicateField) {
            problem.setProperty("field", "code");
        }
        if (ex instanceof QueueUnavailable queue) {
            problem.setProperty("id", queue.id);
            problem.setProperty("queued", false);
        }
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Trả lỗi Campaign, Journey và lịch theo hợp đồng ProblemDetail chung. */
    @ExceptionHandler(JourneyRequestException.class)
    public ResponseEntity<Object> journey(JourneyRequestException ex, WebRequest request) {
        var status =
                switch (ex.kind()) {
                    case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case CONFLICT -> HttpStatus.CONFLICT;
                    case UNPROCESSABLE -> HttpStatus.UNPROCESSABLE_ENTITY;
                };
        var problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setProperty("code", ex.code());
        ex.details().forEach(problem::setProperty);
        return handleExceptionInternal(ex, problem, HttpHeaders.EMPTY, status, request);
    }

    /**
     * Giữ hợp đồng của lỗi HTTP Spring đã nhận diện. Đưa lỗi ngoài dự kiến về phản
     * hồi 500.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        if (ex instanceof ErrorResponse error) {
            return handleExceptionInternal(
                    ex, error.getBody(), error.getHeaders(), error.getStatusCode(), request);
        }
        return handleExceptionInternal(
                ex, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    /**
     * Chuẩn hóa lỗi Spring MVC thành ProblemDetail và đính kèm request ID để tra
     * log.
     * Thông tin lỗi kỹ thuật nằm trong log, còn phản hồi 500 dùng nội dung chung.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        var servlet = ((ServletWebRequest) request).getRequest();
        var problem =
                body instanceof ProblemDetail existing
                        ? existing
                        : ex instanceof ErrorResponse error
                                ? error.getBody()
                                : ProblemDetail.forStatus(status);
        if (ex instanceof MethodArgumentNotValidException validation) {
            problem.setDetail("Dữ liệu gửi lên chưa hợp lệ.");
            problem.setProperty("code", "VALIDATION_FAILED");
            problem.setProperty(
                    "fieldErrors",
                    validation.getBindingResult().getFieldErrors().stream()
                            .map(
                                    field ->
                                            Map.of(
                                                    "field",
                                                    field.getField(),
                                                    "message",
                                                    field.getDefaultMessage() == null
                                                            ? "Giá trị không hợp lệ."
                                                            : field.getDefaultMessage()))
                            .toList());
        } else if (ex instanceof HttpMessageNotReadableException) {
            problem.setDetail("Nội dung JSON không hợp lệ.");
            problem.setProperty("code", "INVALID_JSON");
        } else if (ex instanceof MaxUploadSizeExceededException) {
            problem.setDetail("Tệp CSV vượt giới hạn 5 MiB.");
            problem.setProperty("code", "UPLOAD_TOO_LARGE");
        }
        if (status.value() == 500) {
            problem.setDetail("Hệ thống gặp lỗi. Vui lòng thử lại.");
        }
        if (problem.getDetail() == null) {
            problem.setDetail(problem.getTitle());
        }
        problem.setInstance(URI.create(servlet.getRequestURI()));
        var requestId = servlet.getAttribute(RequestIdFilter.ATTRIBUTE);
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }
        problem.setProperty("requestId", requestId);
        if (problem.getProperties().get("code") == null) {
            problem.setProperty("code", "HTTP_" + status.value());
        }

        if (status.is5xxServerError()) {
            log.error(
                    "HTTP {} {} status={} requestId={}",
                    servlet.getMethod(),
                    problem.getInstance(),
                    status.value(),
                    requestId,
                    ex);
        } else {
            log.warn(
                    "HTTP {} {} status={} code={} requestId={}",
                    servlet.getMethod(),
                    problem.getInstance(),
                    status.value(),
                    problem.getProperties().get("code"),
                    requestId);
        }

        var responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        responseHeaders.set(RequestIdFilter.HEADER, requestId.toString());
        return super.handleExceptionInternal(ex, problem, responseHeaders, status, request);
    }

    static final class QueueUnavailable extends RuntimeException {
        private final UUID id;
        private final URI location;

        QueueUnavailable(UUID id, URI location) {
            super("Bản nháp đã được tạo nhưng hàng đợi đang bận.");
            this.id = id;
            this.location = location;
        }
    }
}
