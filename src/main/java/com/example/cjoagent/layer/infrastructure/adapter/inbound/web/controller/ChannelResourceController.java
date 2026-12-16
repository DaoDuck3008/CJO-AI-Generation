package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import com.example.cjoagent.layer.application.service.ChannelResources;
import com.example.cjoagent.layer.application.service.ChannelResources.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChannelResourceController {
    private final ChannelResources resources;

    @GetMapping("/channel-connectors")
    public List<Connection> connections() {
        return resources.connections();
    }

    @GetMapping("/channel-connectors/{id}")
    public Connection connection(@PathVariable long id) {
        return resources.connection(id);
    }

    @PostMapping("/channel-connectors")
    @ResponseStatus(HttpStatus.CREATED)
    public Connection createConnection(@RequestBody ConnectionInput input) {
        return updateConnection(null, input);
    }

    @PutMapping("/channel-connectors/{id}")
    public Connection updateConnection(@PathVariable Long id, @RequestBody ConnectionInput input) {
        var connection = resources.saveConnection(id, input);
        LocalOperationLog.completed(id == null ? "create" : "update", "channel_connector", connection.id());
        return connection;
    }

    @GetMapping("/message-templates")
    public List<Template> templates(@RequestParam Channel channel) {
        return resources.templates(channel);
    }

    @GetMapping("/message-templates/{id}")
    public Template template(@PathVariable long id, @RequestParam(required = false) Integer version) {
        return resources.template(id, version);
    }

    @PostMapping("/message-templates")
    @ResponseStatus(HttpStatus.CREATED)
    public Template createTemplate(@RequestBody TemplateInput input) {
        return updateTemplate(null, input);
    }

    @PutMapping("/message-templates/{id}")
    public Template updateTemplate(@PathVariable Long id, @RequestBody TemplateInput input) {
        var template = resources.saveTemplate(id, input);
        LocalOperationLog.completed(id == null ? "create" : "update", "message_template", template.id());
        return template;
    }

    @PostMapping("/message-templates/preview")
    public Preview preview(@RequestBody PreviewInput input) {
        if (input.template() == null) {
            throw new com.example.cjoagent.layer.domain.model.ProfileValues.Invalid("template", "Cần có cấu hình mẫu.");
        }
        return resources.preview(input.template(), input.profileId());
    }

    public record PreviewInput(TemplateInput template, String profileId) {}
}
