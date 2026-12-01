package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Biên bản kiểm kê (chi-cuc-bb-kk.md §Tổ kiểm kê): Tổ trưởng / Thư ký ký là người chọn ở lưới Tổ kiểm kê — giao đích
 * danh theo vai trò của dòng (luật {@code SIGNER_ROLE}), không theo quyền kho.
 */
class DocTeamSignersTest {

    private static final String PARAM =
            "{\"person\":\"MEMBER_NAME\",\"roles\":{\"Tổ trưởng\":\"TEAM_LEAD\",\"Thư ký\":\"TEAM_MEMBER\"}}";

    private DocTypeConfigService configService;
    private DocWorkflowSupport workflow;
    private NamedParameterJdbcTemplate jdbc;
    private DocTeamSigners signers;
    private final DocHeader bbkk = DocHeader.builder().docHeaderId(7L).docTypeCode("BBKK").build();

    @BeforeEach
    void setUp() {
        configService = mock(DocTypeConfigService.class);
        workflow = mock(DocWorkflowSupport.class);
        jdbc = mock(NamedParameterJdbcTemplate.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        signers = new DocTeamSigners(configService, workflow, jdbc, messages);
        DocFieldRuleConfigDto rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("MEMBER_ROLE");
        rule.setGridKey("STOCKTAKE_TEAM");
        rule.setRuleKind("SIGNER_ROLE");
        rule.setRuleParam(PARAM);
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setRules(List.of(rule));
        when(configService.fetch("BBKK")).thenReturn(config);
        user("an.nv", "an.nv");
        user("Trần Thị Bình", "binh.tt");
    }

    private void user(String value, String... usernames) {
        when(jdbc.queryForList(anyString(), argThat((Map<String, ?> p) -> p != null && value.equals(p.get("v"))),
                eq(String.class))).thenReturn(List.of(usernames));
    }

    @SafeVarargs
    private void team(Map<String, String>... rows) {
        when(workflow.getGridAttrs(7L)).thenReturn(Map.of("STOCKTAKE_TEAM", List.of(rows)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void leaderAndSecretaryOfTheTeamAreAssignedToTheirSignRoles() {
        team(Map.of("MEMBER_NAME", "an.nv", "MEMBER_ROLE", "Tổ trưởng"),
                Map.of("MEMBER_NAME", "Trần Thị Bình", "MEMBER_ROLE", "Thư ký"),
                Map.of("MEMBER_NAME", "khac", "MEMBER_ROLE", "Thành viên"));

        assertThat(signers.of(bbkk, DocChosenSigners.Mode.STRICT))
                .containsExactlyInAnyOrderEntriesOf(Map.of("TEAM_LEAD", "an.nv", "TEAM_MEMBER", "binh.tt"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unknownOrAmbiguousMemberBlocksSubmitButNotApproval() {
        user("Lê Văn Cường", "cuong1", "cuong2");
        team(Map.of("MEMBER_NAME", "Lê Văn Cường", "MEMBER_ROLE", "Tổ trưởng"));

        assertThatThrownBy(() -> signers.of(bbkk, DocChosenSigners.Mode.STRICT))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.submit.teamMemberUnknown");
        assertThat(signers.of(bbkk, DocChosenSigners.Mode.LENIENT)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void twoLeadersBlockSubmit() {
        team(Map.of("MEMBER_NAME", "an.nv", "MEMBER_ROLE", "Tổ trưởng"),
                Map.of("MEMBER_NAME", "Trần Thị Bình", "MEMBER_ROLE", "Tổ trưởng"));

        assertThatThrownBy(() -> signers.of(bbkk, DocChosenSigners.Mode.STRICT))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.submit.teamRoleDuplicate");
        assertThat(signers.of(bbkk, DocChosenSigners.Mode.LENIENT)).containsExactlyEntriesOf(Map.of("TEAM_LEAD", "an.nv"));
    }

    /**
     * Một người ghi 2 dòng (Tổ trưởng + Thư ký) thì nhận cả 2 bước ký TEAM_LEAD / TEAM_MEMBER — người lập tự ghi tên mình
     * là ký thay 2 khối chữ ký. Gửi duyệt phải chặn; Phê duyệt (dữ liệu cũ) chỉ giữ vai đầu, bước còn lại ký theo vai.
     */
    @Test
    @SuppressWarnings("unchecked")
    void onePersonCannotHoldTwoSignRoles() {
        team(Map.of("MEMBER_NAME", "an.nv", "MEMBER_ROLE", "Tổ trưởng"),
                Map.of("MEMBER_NAME", "an.nv", "MEMBER_ROLE", "Thư ký"));

        assertThatThrownBy(() -> signers.of(bbkk, DocChosenSigners.Mode.STRICT))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.submit.teamMemberTwoRoles");
        assertThat(signers.of(bbkk, DocChosenSigners.Mode.LENIENT)).containsExactlyEntriesOf(Map.of("TEAM_LEAD", "an.nv"));
    }

    @Test
    void docTypeWithoutTeamRuleHasNoAssignedSigners() {
        when(configService.fetch("PNK")).thenReturn(new DocTypeConfigDto());
        assertThat(signers.of(DocHeader.builder().docHeaderId(8L).docTypeCode("PNK").build(),
                DocChosenSigners.Mode.STRICT)).isEmpty();
        assertThat(DocTeamSigners.parse("không phải json")).isNull();
    }
}
