package com.example.cjoagent.layer.application.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.support.EmailTracking;
import com.example.cjoagent.layer.application.support.JourneyEmailSettings;
import com.example.cjoagent.layer.application.support.ResourceUsage;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChannelResourceService {
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{([a-zA-Z][a-zA-Z0-9_]*)}}");
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ProfileService profiles;
    private final ResourceUsage usage;
    private final Environment environment;
    private final JourneyEmailSettings emailSettings;

    public enum Channel {
        EMAIL,
        ZNS
    }

    public record ConnectionInput(
            Channel channel,
            String code,
            String name,
            String provider,
            String secretRef,
            boolean demo) {}

    public record Connection(
            long id,
            Channel channel,
            String code,
            String name,
            String provider,
            String secretRef,
            boolean demo,
            String status) {}

    public record Variable(String name, CdpField.Type type, boolean required, long fieldId) {}

    public record Content(
            String name,
            long connectorId,
            String providerTemplateCode,
            String unit,
            String title,
            String body,
            String button,
            List<Variable> variables) {}

    static final String MISSING_VALUE = "Hồ sơ thiếu giá trị";

    public record TemplateInput(Channel channel, String code, Content content) {}

    public record Template(long id, Channel channel, String code, int version, Content content) {}

    public record Value(String name, String value, String issue) {}

    public record Preview(String title, String body, List<Value> values) {}

    public record CheckItem(String label, boolean ok, String detail) {}

    public record ConnectionCheck(boolean ready, List<CheckItem> items) {}

    /** Chỉ Email qua Resend có đường gửi thật. */
    public static boolean liveSupported(Connection connection) {
        return connection.channel() == Channel.EMAIL
                && "RESEND".equalsIgnoreCase(connection.provider());
    }

    /** Kiểm tra cấu hình tại chỗ, không gọi nhà cung cấp và không trả giá trị secret. */
    public ConnectionCheck check(long id) {
        var connection = connection(id);
        if (connection.demo()) {
            return new ConnectionCheck(
                    true, List.of(new CheckItem("Chế độ", true, "Giả lập, không gửi ra ngoài.")));
        }
        if (!liveSupported(connection)) {
            return new ConnectionCheck(
                    false,
                    List.of(
                            new CheckItem(
                                    "Nhà cung cấp",
                                    false,
                                    "Hiện chỉ Email qua RESEND gửi thật được.")));
        }
        var ref = Objects.toString(connection.secretRef(), "RESEND_API_KEY");
        var allowedName = ref.matches("RESEND_API_KEY(?:_[A-Z0-9_]{1,100})?");
        var key = allowedName ? environment.getProperty(ref, "") : "";
        if (key.isBlank() && "RESEND_API_KEY".equals(ref)) {
            key = environment.getProperty("resend.api-key", "");
        }
        var items =
                List.of(
                        new CheckItem(
                                "Tên biến khóa", allowedName, "Cần bắt đầu bằng RESEND_API_KEY."),
                        new CheckItem(
                                "Khóa API", !key.isBlank(), "Biến " + ref + " phải có giá trị."),
                        new CheckItem(
                                "Cho phép gửi thật", emailSettings.live(), "Bật resend.enabled."),
                        new CheckItem(
                                "Địa chỉ gửi",
                                !emailSettings.from().isBlank(),
                                "Khai báo resend.from."));
        return new ConnectionCheck(items.stream().allMatch(CheckItem::ok), items);
    }

    /** Xóa kết nối khi không còn mẫu, Journey hay lịch sử gửi tham chiếu. */
    @Transactional
    public void deleteConnection(long id) {
        connection(id);
        ResourceUsage.requireUnused(usage.connector(id));
        jdbc.update("DELETE FROM channel_connectors WHERE id=?", id);
    }

    /** Xóa mẫu cùng mọi phiên bản khi chưa được Journey hay lịch sử gửi dùng. */
    @Transactional
    public void deleteTemplate(long id) {
        template(id, null);
        ResourceUsage.requireUnused(usage.template(id));
        jdbc.update("DELETE FROM template_versions WHERE template_id=?", id);
        jdbc.update("DELETE FROM message_templates WHERE id=?", id);
    }

    /** Đọc cấu hình và suy ra trạng thái từ chế độ demo và tên biến môi trường đã khai báo. */
    public List<Connection> connections() {
        return jdbc.query(
                "SELECT * FROM channel_connectors ORDER BY channel, code",
                (rs, i) -> {
                    String ref = rs.getString("secret_ref");
                    boolean demo = rs.getBoolean("demo");
                    return new Connection(
                            rs.getLong("id"),
                            Channel.valueOf(rs.getString("channel")),
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getString("provider"),
                            ref,
                            demo,
                            demo ? "DEMO" : ref == null ? "MISSING_CONFIGURATION" : "DECLARED");
                });
    }

    /** Tìm kết nối theo ID để hiển thị chi tiết hoặc kiểm tra mẫu gửi. */
    public Connection connection(long id) {
        return connections().stream()
                .filter(c -> c.id() == id)
                .findFirst()
                .orElseThrow(ProfileImportRepositoryPort.Missing::new);
    }

    /** Lưu cấu hình kết nối theo kênh. Trường secret chỉ nhận tên biến môi trường. */
    public Connection saveConnection(Long id, ConnectionInput input) {
        var channel = channel(input.channel());
        var code = code(input.code());
        var name = required("name", input.name(), 160);
        var provider = required("provider", input.provider(), 80);
        var ref =
                input.secretRef() == null || input.secretRef().isBlank()
                        ? null
                        : input.secretRef().strip();
        if (ref != null && !ref.matches("[A-Z_][A-Z0-9_]{0,127}")) {
            throw new Invalid("secretRef", "Nhập tên biến môi trường.");
        }
        try {
            if (id == null) {
                return connection(
                        insert(
                                """
                                INSERT INTO channel_connectors(channel,code,name,provider,secret_ref,demo) VALUES (?,?,?,?,?,?)
                                """,
                                channel.name(),
                                code,
                                name,
                                provider,
                                ref,
                                input.demo()));
            }
            if (connection(id).channel() != channel) {
                throw new Invalid("channel", "Kênh kết nối đã được cố định.");
            }
            jdbc.update(
                    "UPDATE channel_connectors SET code=?, name=?, provider=?, secret_ref=?, demo=?"
                            + " WHERE id=?",
                    code,
                    name,
                    provider,
                    ref,
                    input.demo(),
                    id);
            return connection(id);
        } catch (DuplicateKeyException ex) {
            throw new ProfileService.Conflict("Mã kết nối đã tồn tại trong kênh.");
        }
    }

    /** Đọc mỗi mẫu cùng phiên bản hiện hành để lập danh sách theo kênh. */
    public List<Template> templates(Channel channel) {
        return jdbc.query(
                """
                SELECT t.*, v.version, v.content FROM message_templates t JOIN template_versions v
                ON t.id=v.template_id AND t.current_version=v.version WHERE t.channel=? ORDER BY t.code
                """,
                (rs, i) ->
                        new Template(
                                rs.getLong("id"),
                                channel,
                                rs.getString("code"),
                                rs.getInt("version"),
                                decode(rs.getString("content"))),
                channel.name());
    }

    /** Các phiên bản còn lưu của một mẫu, mới nhất trước. */
    public List<Integer> versions(long id) {
        template(id, null);
        return jdbc.queryForList(
                "SELECT version FROM template_versions WHERE template_id=? ORDER BY version DESC",
                Integer.class,
                id);
    }

    /** Đọc nội dung bản hiện hành hoặc một phiên bản cụ thể vẫn được lưu. */
    public Template template(long id, Integer version) {
        return jdbc
                .query(
                        """
                        SELECT t.*, v.version, v.content FROM message_templates t JOIN template_versions v
                        ON t.id=v.template_id AND v.version=COALESCE(?, t.current_version) WHERE t.id=?
                        """,
                        (rs, i) ->
                                new Template(
                                        id,
                                        Channel.valueOf(rs.getString("channel")),
                                        rs.getString("code"),
                                        rs.getInt("version"),
                                        decode(rs.getString("content"))),
                        version,
                        id)
                .stream()
                .findFirst()
                .orElseThrow(ProfileImportRepositoryPort.Missing::new);
    }

    /**
     * Giữ bất biến từng phiên bản. Khi mẫu đổi, khóa bản ghi chính, thêm phiên bản và cập nhật con trỏ trong cùng giao dịch.
     * Nếu mã và nội dung giống bản hiện hành, trả ngay phiên bản đó.
     */
    @Transactional
    public Template saveTemplate(Long id, TemplateInput input) {
        var channel = channel(input.channel());
        var code = code(input.code());
        validate(channel, input.content());
        int version = 1;
        try {
            if (id == null) {
                id =
                        insert(
                                "INSERT INTO message_templates(channel,code,current_version) VALUES"
                                        + " (?,?,?)",
                                channel.name(),
                                code,
                                version);
            } else {
                var current =
                        jdbc
                                .query(
                                        "SELECT current_version FROM message_templates WHERE id=?"
                                                + " FOR UPDATE",
                                        (rs, i) -> rs.getInt(1),
                                        id)
                                .stream()
                                .findFirst()
                                .orElseThrow(ProfileImportRepositoryPort.Missing::new);
                var previous = template(id, current);
                if (previous.channel() != channel) {
                    throw new Invalid("channel", "Kênh mẫu đã được cố định.");
                }
                if (previous.code().equals(code) && previous.content().equals(input.content())) {
                    return previous;
                }
                version = current + 1;
            }
            jdbc.update(
                    "INSERT INTO"
                            + " template_versions(template_id,version,channel,connector_id,content)"
                            + " VALUES (?,?,?,?,?)",
                    id,
                    version,
                    channel.name(),
                    input.content().connectorId(),
                    encode(input.content()));
            jdbc.update(
                    "UPDATE message_templates SET code=?, current_version=? WHERE id=?",
                    code,
                    version,
                    id);
            return template(id, version);
        } catch (DuplicateKeyException ex) {
            throw new ProfileService.Conflict("Mã mẫu đã tồn tại trong kênh.");
        }
    }

    /** Đối chiếu kênh kết nối, kiểu CDPField và khai báo biến trong tiêu đề, nội dung. */
    private Map<Long, CdpField> validate(Channel channel, Content content) {
        if (content == null) {
            throw new Invalid("content", "Cần có nội dung mẫu.");
        }
        required("name", content.name(), 160);
        required("title", content.title(), 240);
        required("body", content.body(), 100_000);
        if (connection(content.connectorId()).channel() != channel) {
            throw new Invalid("connectorId", "Kết nối khác kênh.");
        }
        if (channel == Channel.ZNS) {
            required("providerTemplateCode", content.providerTemplateCode(), 80);
            required("unit", content.unit(), 160);
            required("button", content.button(), 80);
        }
        var fields =
                profiles.fields().stream().collect(Collectors.toMap(CdpField::id, field -> field));
        if (channel == Channel.EMAIL) {
            EmailTracking.validateTemplate(content.body());
        }
        var vars = new java.util.HashSet<String>();
        if (content.variables() == null || content.variables().size() > 50) {
            throw new Invalid("variables", "Cần danh sách tối đa 50 biến.");
        }
        for (var variable : content.variables()) {
            if (variable == null
                    || variable.name() == null
                    || !variable.name().matches("[a-zA-Z][a-zA-Z0-9_]{0,63}")
                    || !vars.add(variable.name())) {
                throw new Invalid("variables", "Tên biến không hợp lệ hoặc bị trùng.");
            }
            var field = fields.get(variable.fieldId());
            if (field == null || field.type() != variable.type()) {
                throw new Invalid(
                        "variables." + variable.name(), "CDPField không tồn tại hoặc khác kiểu.");
            }
        }
        var text = content.title() + "\n" + content.body();
        if (VARIABLE.matcher(text).results().anyMatch(match -> !vars.contains(match.group(1)))
                || VARIABLE.matcher(text).replaceAll("").contains("{{")) {
            throw new Invalid(
                    "variables",
                    "Kiểm tra cú pháp và ánh xạ của các biến trong tiêu đề và nội dung.");
        }
        return fields;
    }

    /** Điền biến từ hồ sơ mẫu, định dạng ngày giờ theo múi giờ Việt Nam và trả lỗi riêng cho từng biến. */
    public Preview preview(TemplateInput input, String externalId) {
        return renderForProfile(
                input, profiles.get(ProfileValues.id(required("profileId", externalId, 255))));
    }

    /** Điền nội dung theo hồ sơ runtime đã đọc, dùng cùng hợp đồng với preview. */
    public Preview renderForProfile(TemplateInput input, ProfileService.Profile profile) {
        var channel = channel(input.channel());
        var fields = validate(channel, input.content());
        var values = new LinkedHashMap<String, Value>();
        for (var variable : input.content().variables()) {
            var field = fields.get(variable.fieldId());
            var raw = profile.attributes().get(field.code());
            String value = Objects.toString(raw, "");
            String issue = value.isBlank() && variable.required() ? MISSING_VALUE : null;
            if (!value.isBlank()) {
                try {
                    ProfileValues.encode(field, value);
                    if (field.type() == CdpField.Type.DATETIME) {
                        value = DATE_TIME.format(Instant.parse(value));
                    }
                    if (field.type() == CdpField.Type.DATE) {
                        value = DATE.format(LocalDate.parse(value));
                    }
                } catch (RuntimeException ex) {
                    issue = "Giá trị không đúng kiểu";
                    value = "";
                }
            }
            values.put(variable.name(), new Value(variable.name(), value, issue));
        }
        var content = input.content();
        return new Preview(
                render(content.title(), values, false),
                render(content.body(), values, channel == Channel.EMAIL),
                List.copyOf(values.values()));
    }

    /** Thay token bằng giá trị đã định dạng. Với Email, escape giá trị chèn vào HTML. */
    private String render(String text, Map<String, Value> values, boolean html) {
        return VARIABLE.matcher(text)
                .replaceAll(
                        match -> {
                            var value = values.get(match.group(1));
                            String replacement =
                                    value.issue() == null
                                            ? value.value()
                                            : "[" + value.name() + "]";
                            return java.util.regex.Matcher.quoteReplacement(
                                    html ? HtmlUtils.htmlEscape(replacement) : replacement);
                        });
    }

    private Channel channel(Channel channel) {
        if (channel == null) {
            throw new Invalid("channel", "Cần chọn kênh.");
        }
        return channel;
    }

    private String code(String raw) {
        String value = required("code", raw, 64);
        if (!value.matches("[a-z0-9][a-z0-9_-]*")) {
            throw new Invalid("code", "Mã chỉ gồm chữ thường, số, gạch ngang và gạch dưới.");
        }
        return value;
    }

    private String required(String field, String value, int max) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new Invalid(field, "Cần nhập giá trị tối đa " + max + " ký tự.");
        }
        return value.strip();
    }

    private long insert(String sql, Object... values) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(
                connection -> {
                    var statement =
                            connection.prepareStatement(
                                    sql, java.sql.Statement.RETURN_GENERATED_KEYS);
                    for (int i = 0; i < values.length; i++) {
                        statement.setObject(i + 1, values[i]);
                    }
                    return statement;
                },
                keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    private String encode(Content content) {
        try {
            return mapper.writeValueAsString(content);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Content decode(String content) {
        try {
            return mapper.readValue(content, Content.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
