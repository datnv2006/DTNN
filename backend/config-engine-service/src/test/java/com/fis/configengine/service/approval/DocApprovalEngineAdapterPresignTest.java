package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.quality.QualityDocumentPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Người lập ký trước chân chưa tới lượt chỉ bật cho loại khai QUALITY_POLICY vtPrototype / submitSignPin (QLCL). */
class DocApprovalEngineAdapterPresignTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final DocTypeConfigService configs = mock(DocTypeConfigService.class);
    private final DocApprovalEngineAdapter adapter =
            new DocApprovalEngineAdapter(configs, null, null, null, null, null, null, null, null);

    DocApprovalEngineAdapterPresignTest() {
        ReflectionTestUtils.setField(adapter, "objectMapper", mapper);
    }

    private static DocFieldRuleConfigDto rule(String kind, String param) {
        DocFieldRuleConfigDto r = new DocFieldRuleConfigDto();
        r.setRuleKind(kind);
        r.setRuleParam(param);
        return r;
    }

    private void config(String code, DocFieldRuleConfigDto... rules) {
        DocTypeConfigDto dto = new DocTypeConfigDto();
        dto.setRules(List.of(rules));
        when(configs.fetch(code)).thenReturn(dto);
    }

    private static DocHeader doc(String code) {
        DocHeader h = new DocHeader();
        h.setDocTypeCode(code);
        return h;
    }

    @Test
    void coVtPrototypeHoacSubmitSignPin_thiBat() {
        config("BBKTDK", rule("QUALITY_POLICY", "{\"submitSignPin\":true}"));
        config("BBKTNQ", rule("ACTION_POLICY", "{}"), rule("QUALITY_POLICY", "{\"vtPrototype\":true}"));

        assertThat(adapter.initiatorPresign(doc("BBKTDK"))).isTrue();
        assertThat(adapter.initiatorPresign(doc("BBKTNQ"))).isTrue();
    }

    @Test
    void khongCoCo_coCoFalse_hoacLoaiNhapXuat_thiTat() {
        config("PNK", rule("ACTION_POLICY", "{\"submitSignPin\":true}"));
        config("BBX", rule("QUALITY_POLICY", "{\"submitSignPin\":false,\"labStyle\":true}"));

        assertThat(adapter.initiatorPresign(doc("PNK"))).isFalse();
        assertThat(adapter.initiatorPresign(doc("BBX"))).isFalse();
        assertThat(adapter.initiatorPresign(doc(null))).isFalse();
    }

    @Test
    void docCauHinhLoi_thiTat_khongNem() {
        when(configs.fetch("LOI")).thenThrow(new IllegalStateException("db"));

        assertThat(adapter.initiatorPresign(doc("LOI"))).isFalse();
    }

    @Test
    void luatHong_boQua() {
        assertThat(QualityDocumentPolicy.initiatorSignsOwnStep(
                List.of(rule("QUALITY_POLICY", "{khong-phai-json"), rule("QUALITY_POLICY", "{\"vtPrototype\":true}")),
                mapper)).isTrue();
        assertThat(QualityDocumentPolicy.initiatorSignsOwnStep(null, mapper)).isFalse();
    }
}
