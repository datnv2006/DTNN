package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.approval.DocChosenSigners.Mode;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Người ký chọn trên chứng từ ⇒ signRole → username (vai theo chức vụ SYNC_POSITION, hoặc SOURCE_REF ô đầu form). */
class DocChosenSignersTest {

    private final DocTypeRepository typeRepo = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocChosenSigners signers = new DocChosenSigners(typeRepo, fieldRepo, workflow, jdbc, messages, null, null);

    /** USERNAME chuẩn trong SYNC_USER → SIGN_ROLE (giả lập SYNC_USER ⨝ SYNC_POSITION). */
    private static final Map<String, String> ROLES = Map.of(
            "demo.thukho.hn01", "KEEPER", "demo.ktv.hn01", "PRESERV_TECH", "tdk.a", "SITE_HEAD", "tdk.b", "SITE_HEAD",
            "thukho.b", "KEEPER", "nguoi.lap", "CREATOR");

    @BeforeEach
    void setUp() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(typeRepo.findByCodeIgnoreCase("BBKTNK_CL"))
                .thenReturn(Optional.of(DocType.builder().docTypeId(292L).build()));
        doAnswer(i -> {
            RowCallbackHandler h = i.getArgument(2);
            @SuppressWarnings("unchecked")
            Iterable<String> names = (Iterable<String>) ((Map<String, Object>) i.getArgument(1)).get("names");
            for (String n : names) {
                for (Map.Entry<String, String> e : ROLES.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(n)) {
                        ResultSet rs = mock(ResultSet.class);
                        when(rs.getString("USERNAME")).thenReturn(e.getKey());
                        when(rs.getString("SIGN_ROLE")).thenReturn(e.getValue());
                        h.processRow(rs);
                    }
                }
            }
            return null;
        }).when(jdbc).query(anyString(), anyMap(), any(RowCallbackHandler.class));
    }

    private static DocTypeField field(String grid, String key, String sourceKind, String ref) {
        return DocTypeField.builder().docTypeId(292L).gridKey(grid).fieldKey(key).sourceKind(sourceKind)
                .sourceRef(ref).status(1).build();
    }

    private static DocTypeField person(String grid) {
        return field(grid, "MEMBER_NAME", "SIGNER", "*");
    }

    private static DocTypeField tick(String grid) {
        return field(grid, "IS_SIGNER", null, null);
    }

    private static Map<String, String> row(String user, String tick) {
        Map<String, String> r = new LinkedHashMap<>();
        r.put("MEMBER_NAME", user);
        if (tick != null) {
            r.put("IS_SIGNER", tick);
        }
        return r;
    }

    private static DocHeader doc() {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(535L);
        h.setDocTypeCode("BBKTNK_CL");
        return h;
    }

    private void fields(DocTypeField... f) {
        when(fieldRepo.findByDocTypeId(292L)).thenReturn(List.of(f));
    }

    private void grids(Map<String, List<Map<String, String>>> rows) {
        when(workflow.getGridAttrs(535L)).thenReturn(rows);
    }

    @Test
    void luoiCoCotTick_chiLayDongTick_theoVaiChucVu_tenChuanTrongSyncUser() {
        fields(person("MEMBERS"), tick("MEMBERS"));
        grids(Map.of("MEMBERS", List.of(row("Demo.Thukho.HN01", "1"), row("tdk.a", ""), row("demo.ktv.hn01", "true"))));

        assertThat(signers.of(doc(), Mode.STRICT))
                .containsExactlyInAnyOrderEntriesOf(Map.of("KEEPER", "demo.thukho.hn01", "PRESERV_TECH", "demo.ktv.hn01"));
    }

    @Test
    void cungLuoiTick_haiNguoiCungVai_guiDuyetBaoLoi_pheDuyetBoVai() {
        fields(person("MEMBERS"), tick("MEMBERS"));
        grids(Map.of("MEMBERS", List.of(row("tdk.a", "1"), row("tdk.b", "1"), row("demo.ktv.hn01", "1"))));
        DocHeader doc = doc();

        assertThatThrownBy(() -> signers.of(doc, Mode.STRICT)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.submit.signerDuplicateRole");
        assertThat(signers.of(doc(), Mode.LENIENT)).containsExactlyEntriesOf(Map.of("PRESERV_TECH", "demo.ktv.hn01"));
    }

    @Test
    void haiLuoiKhacNhauTrungVai_khongDoan_boVai_khongBaoLoi() {
        fields(person("DELIVERER_MEMBERS"), tick("DELIVERER_MEMBERS"), person("RECEIVER_MEMBERS"),
                tick("RECEIVER_MEMBERS"));
        grids(Map.of("DELIVERER_MEMBERS", List.of(row("demo.thukho.hn01", "1")),
                "RECEIVER_MEMBERS", List.of(row("thukho.b", "1"), row("tdk.a", "1"))));

        assertThat(signers.of(doc(), Mode.STRICT)).containsExactlyEntriesOf(Map.of("SITE_HEAD", "tdk.a"));
    }

    @Test
    void dongTickUuTien_dongKhongTickChiLapVaiTrong_khongHuyLuaChon() {
        // lưới không tick đứng TRƯỚC lưới có tick — thứ tự lưới không được làm mất người đã tick
        fields(person("REPS"), person("MEMBERS"), tick("MEMBERS"));
        grids(Map.of("REPS", List.of(row("thukho.b", null), row("demo.ktv.hn01", null)),
                "MEMBERS", List.of(row("demo.thukho.hn01", "1"))));

        assertThat(signers.of(doc(), Mode.STRICT))
                .containsExactlyInAnyOrderEntriesOf(Map.of("KEEPER", "demo.thukho.hn01", "PRESERV_TECH", "demo.ktv.hn01"));
    }

    @Test
    void luoiKhongTick_haiNguoiCungVai_boVai_vaBoNguoiKhongCoVai() {
        fields(person("MEMBERS"));
        grids(Map.of("MEMBERS", List.of(row("demo.thukho.hn01", null), row("tdk.a", null), row("tdk.b", null),
                row("nguoi.ngoai", null))));

        assertThat(signers.of(doc(), Mode.STRICT)).containsExactlyEntriesOf(Map.of("KEEPER", "demo.thukho.hn01"));
    }

    @Test
    void nguoiDuocTickKhongCoVaiKy_guiDuyetBaoLoi_pheDuyetBoQua() {
        fields(person("MEMBERS"), tick("MEMBERS"));
        grids(Map.of("MEMBERS", List.of(row("nguoi.ngoai", "1"))));
        DocHeader doc = doc();

        assertThatThrownBy(() -> signers.of(doc, Mode.STRICT)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.submit.signerNoRole");
        assertThat(signers.of(doc(), Mode.LENIENT)).isEmpty();
    }

    @Test
    void oDauFormNguonSigner_vaiTheoSourceRef_vaBoVaiNguoiLap() {
        fields(field(null, "SITE_HEAD_USER", "SIGNER", "SITE_HEAD"), person("MEMBERS"));
        when(workflow.getAttrs(any(DocHeader.class))).thenReturn(Map.of("SITE_HEAD_USER", "tdk.b"));
        grids(Map.of("MEMBERS", List.of(row("nguoi.lap", null))));

        assertThat(signers.of(doc(), Mode.STRICT)).containsExactlyEntriesOf(Map.of("SITE_HEAD", "tdk.b"));
    }

    @Test
    void khongCoCotChonNguoi_khongDocLuoi() {
        fields(tick("MEMBERS"));

        assertThat(signers.of(doc(), Mode.STRICT)).isEmpty();
    }
}
