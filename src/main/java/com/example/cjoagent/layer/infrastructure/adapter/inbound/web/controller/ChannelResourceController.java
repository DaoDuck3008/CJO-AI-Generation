package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.service.ChannelResources;
import com.example.cjoagent.layer.application.service.ChannelResources.*;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChannelResourceController {
    private final ChannelResources resources;

    /** Liệt kê kết nối Email và ZNS, kèm trạng thái và tên biến môi trường tham chiếu. */
    @GetMapping("/channel-connectors")
    public List<Connection> connections() {
        return resources.connections();
    }

    /** Đọc cấu hình của một kết nối theo ID số. */
    @GetMapping("/channel-connectors/{id}")
    public Connection connection(@PathVariable long id) {
        return resources.connection(id);
    }

    /** Tạo kết nối mới cho kênh được chọn và trả HTTP 201. */
    @PostMapping("/channel-connectors")
    @ResponseStatus(HttpStatus.CREATED)
    public Connection createConnection(@RequestBody ConnectionInput input) {
        return updateConnection(null, input);
    }

    /** Sửa cấu hình kết nối theo ID. Kênh ban đầu của kết nối được giữ cố định. */
    @PutMapping("/channel-connectors/{id}")
    public Connection updateConnection(@PathVariable Long id, @RequestBody ConnectionInput input) {
        var connection = resources.saveConnection(id, input);
        LocalOperationLog.completed(
                id == null ? "create" : "update", "channel_connector", connection.id());
        return connection;
    }

    /** Liệt kê phiên bản hiện hành của các mẫu thuộc kênh yêu cầu. */
    @GetMapping("/message-templates")
    public List<Template> templates(@RequestParam Channel channel) {
        return resources.templates(channel);
    }

    /** Đọc mẫu theo ID. Có thể truyền số phiên bản để xem nội dung lịch sử. */
    @GetMapping("/message-templates/{id}")
    public Template template(
            @PathVariable long id, @RequestParam(required = false) Integer version) {
        return resources.template(id, version);
    }

    /** Tạo mẫu gửi và phiên bản đầu tiên sau khi kiểm tra kết nối, nội dung và biến. */
    @PostMapping("/message-templates")
    @ResponseStatus(HttpStatus.CREATED)
    public Template createTemplate(@RequestBody TemplateInput input) {
        return updateTemplate(null, input);
    }

    /** Lưu mẫu gửi đã chỉnh sửa, trả thông tin phiên bản được dùng sau khi lưu. */
    @PutMapping("/message-templates/{id}")
    public Template updateTemplate(@PathVariable Long id, @RequestBody TemplateInput input) {
        var template = resources.saveTemplate(id, input);
        LocalOperationLog.completed(
                id == null ? "create" : "update", "message_template", template.id());
        return template;
    }

    /** Render cấu hình mẫu gửi trong request với mã hồ sơ mẫu để người dùng kiểm tra biến. */
    @PostMapping("/message-templates/preview")
    public Preview preview(@RequestBody PreviewInput input) {
        if (input.template() == null) {
            throw new com.example.cjoagent.layer.domain.model.ProfileValues.Invalid(
                    "template", "Cần có cấu hình mẫu.");
        }
        return resources.preview(input.template(), input.profileId());
    }

    public record PreviewInput(TemplateInput template, String profileId) {}
}
