package com.example.cjoagent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndex.Document;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.application.service.SegmentService.Draft;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import com.example.cjoagent.layer.domain.model.SegmentFilter.Condition;
import com.example.cjoagent.layer.domain.model.SegmentFilter.Mode;
import com.example.cjoagent.layer.domain.model.SegmentFilter.Operator;

@EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_segment_test")
@ActiveProfiles("segment-test")
@SpringBootTest(
        properties = {"cjo.generation.deepseek.api-key=smoke-test", "cjo.profiles.storage=local"})
class SegmentSmokeTest {
    @Autowired ProfileService profiles;
    @Autowired SegmentService segments;
    @Autowired ProfileIndex profilesIndex;

    @DynamicPropertySource
    static void index(DynamicPropertyRegistry registry) {
        var name = "cjo-segment-test-" + UUID.randomUUID();
        registry.add("cjo.profiles.index", () -> name);
    }

    @Test
    void persistsFiltersAndQueriesTypedProfiles() {
        var definitions = profiles.fields();
        profilesIndex.ensureMapping(definitions);
        writeProfile(
                "segment-zero",
                Map.of("full_name", "Khách A", "visit_count", "0", "subscribed", "false"),
                definitions);
        writeProfile("segment-missing", Map.of("full_name", "Khách B"), definitions);
        var fields = definitions.stream().collect(Collectors.toMap(CdpField::code, CdpField::id));
        var zero = new Condition(fields.get("visit_count"), Operator.EQ, List.of("0"));
        var notTrue = new Condition(fields.get("subscribed"), Operator.NE, List.of("true"));
        var empty = new Condition(fields.get("subscribed"), Operator.EMPTY, List.of());
        var all = new SegmentFilter(Mode.ALL, List.of(zero, notTrue));
        var saved = segments.save(null, new Draft("Có số lượt và chưa đăng ký", all));
        assertThat(segments.get(saved.id())).isEqualTo(saved);
        assertThat(segments.preview(all, null, 10).items())
                .extracting(ProfileService.Profile::externalId)
                .containsExactly("segment-zero");
        assertThat(segments.preview(new SegmentFilter(Mode.ALL, List.of(empty)), null, 10).items())
                .extracting(ProfileService.Profile::externalId)
                .containsExactly("segment-missing");

        var any = new SegmentFilter(Mode.ANY, List.of(zero, empty));
        assertThat(segments.save(saved.id(), new Draft("Đã sửa", any)).id()).isEqualTo(saved.id());
        var first = segments.preview(any, null, 1);
        assertThat(first.nextCursor()).isNotNull();
        var second = segments.preview(any, first.nextCursor(), 1);
        assertThat(second.nextCursor()).isNull();
        assertThat(
                        List.of(
                                first.items().getFirst().externalId(),
                                second.items().getFirst().externalId()))
                .containsExactlyInAnyOrder("segment-zero", "segment-missing");
    }

    private void writeProfile(
            String externalId, Map<String, String> values, List<CdpField> fields) {
        var attributes = ProfileValues.patch(values, fields);
        var document =
                new Document(
                        ProfileValues.id(externalId), externalId, attributes, "segment-test", 0, 0);
        assertThat(profilesIndex.write(document, null)).isTrue();
    }
}
