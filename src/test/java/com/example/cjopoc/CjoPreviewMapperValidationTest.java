package com.example.cjopoc;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjopoc.layer.application.service.CjoPreviewMapper;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.domain.model.CjoDraft;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.CjoDraft.Status;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.local.ClasspathDemoResources;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class CjoPreviewMapperValidationTest {
    private final ObjectMapper json = new ObjectMapper();
    private final CjoPreviewMapper mapper = new CjoPreviewMapper();

    @Test
    void rejectsZnsOutputWithAnUnavailableField() throws Exception {
        rejects(List.of(root(), new Node("zns", "start", null, ActivationNodeType.ZNS, "ZNS", "zns_xac_nhan_tu_van",
                json.readTree("""
                        {"zns":{"fieldMappings":[{"outputField":"ho_ten","fieldKey":"ngoai_danh_muc"}]}}
                        """))), "CDP field");
    }

    @Test
    void rejectsZnsOutputMissingATemplateParameter() throws Exception {
        rejects(List.of(root(), new Node("zns", "start", null, ActivationNodeType.ZNS, "ZNS", "zns_xac_nhan_tu_van",
                json.readTree("""
                        {"zns":{"fieldMappings":[{"outputField":"ho_ten","fieldKey":"ho_ten"}]}}
                        """))), "Thiếu mapping");
    }

    @Test
    void rejectsModelGeneratedMixedContactJourney() throws Exception {
        var email = new Node("email", "start", null, ActivationNodeType.EMAIL, "Email", "gioi_thieu_cntt", null);
        var zns = new Node("zns", "email", null, ActivationNodeType.ZNS, "ZNS", "zns_xac_nhan_tu_van", null);
        rejects(List.of(root(), email, zns), "chưa hỗ trợ trộn EMAIL và ZNS", false);
    }

    @Test
    void blocksModelGeneratedTemplateAndConfigOutsideTheContract() throws Exception {
        var invalidTemplate = new Node("email", "start", null, ActivationNodeType.EMAIL, "Email", "ngoai_danh_muc", null);
        rejects(List.of(root(), invalidTemplate), "Mẫu email nằm ngoài danh mục");

        var invalidWait = new Node("wait", "start", null, ActivationNodeType.WAIT_DURATION, "Wait", null,
                json.readTree("""
                        {"waitDuration":{"amount":24,"unit":"HOURS","connectorId":"ngoai_danh_muc"}}
                        """));
        rejects(List.of(root(), invalidWait), "ngoài schema");
    }

    @Test
    void rejectsEmailActionAfterZnsEvenIfEmailAppearsEarlier() throws Exception {
        var email = new Node("email", "start", null, ActivationNodeType.EMAIL, "Email", "gioi_thieu_cntt", null);
        var zns = new Node("zns", "email", null, ActivationNodeType.ZNS, "ZNS", "zns_xac_nhan_tu_van",
                json.readTree("""
                        {"zns":{"fieldMappings":[{"outputField":"ho_ten","fieldKey":"ho_ten"},
                                                 {"outputField":"lich_tu_van","fieldKey":"lich_tu_van"}]}}
                        """));
        var check = new Node("check", "zns", null, ActivationNodeType.CHECK_INTERACTION, "Tra log", null,
                json.readTree("""
                        {"checkInteraction":{"action":"VIEW"}}
                        """));
        var yes = new Node("yes", "check", true, ActivationNodeType.EMAIL, "Có", "moi_tu_van", null);
        var no = new Node("no", "check", false, ActivationNodeType.EMAIL, "Không", "nhac_dang_ky", null);
        rejects(List.of(root(), email, zns, check, yes, no), "Action checkInteraction chưa hợp lệ");
    }

    @Test
    void rejectsConditionOutsideTheFieldCatalogOrMissingABranch() throws Exception {
        var condition = new Node("check", "start", null, ActivationNodeType.CHECK_CONDITION, "Kiểm tra hạng", null,
                json.readTree("""
                        {"checkCondition":{"logicalOperator":"AND","conditionGroups":[{"logicalOperator":"AND",
                         "conditionItems":[{"fieldKey":"ngoai_danh_muc","comparisonOperator":"EQUAL",
                                            "cdpFieldValue":"Gold"}]}]}}
                        """));
        var yes = new Node("yes", "check", true, ActivationNodeType.EMAIL, "Có", "moi_tu_van", null);
        var no = new Node("no", "check", false, ActivationNodeType.EMAIL, "Không", "nhac_dang_ky", null);
        rejects(List.of(root(), condition, yes, no), "CDP field của CHECK_CONDITION nằm ngoài danh mục");
        rejects(List.of(root(), condition, yes), "CHECK_CONDITION cần một nhánh true và một nhánh false");
    }

    private Node root() throws Exception {
        return new Node("start", null, null, ActivationNodeType.SCHEDULED, "Bắt đầu", null,
                json.readTree("""
                        {"scheduled":{"startAt":"2027-01-15T01:00:00Z"}}
                        """));
    }

    private void rejects(List<Node> nodes, String problem) throws Exception {
        rejects(nodes, problem, true);
    }

    private void rejects(List<Node> nodes, String problem, boolean extendedJourney) throws Exception {
        var catalog = new ClasspathDemoResources(json).read();
        var draft = new CjoDraft(UUID.randomUUID(), UUID.randomUUID(), 3, "demo", Status.RUNNING, null, null);
        var result = new Result(Outcome.GENERATED, "Tên", "cntt_quan_tam", nodes, List.of());
        assertThatThrownBy(() -> mapper.map(draft, result, catalog, extendedJourney)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(problem);
    }
}
