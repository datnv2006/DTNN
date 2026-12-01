package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.fis.configengine.service.impl.DocTemplateRenderServiceJoinTest.field;
import static com.fis.configengine.service.impl.DocTemplateRenderServiceJoinTest.patternFields;
import static org.assertj.core.api.Assertions.assertThat;

/** Phần tĩnh của {@link DocTemplateGridJoin}: nhận diện bước JOIN, dấu nối, lưới chỉ để ghép (Jasper bỏ datasource). */
class DocTemplateGridJoinTest {

    @Test
    void separator_giuNguyenKhoangTrang_joinTranDungMacDinh() {
        assertThat(DocTemplateGridJoin.separator(field("${A}", "X", "OPTION_LABEL+JOIN: - ", null))).isEqualTo(" - ");
        assertThat(DocTemplateGridJoin.separator(field("${A}", "X", "JOIN", null))).isEqualTo("; ");
        assertThat(DocTemplateGridJoin.separator(field("${A}", "X", "UPPER", null))).isNull();
    }

    @Test
    void onlyFeedsJoin_luoiChiDeGhep_true_coOTuIn_false() {
        List<DocTemplateFieldConfigDto> helpersOnly = patternFields("JOIN:; ");
        assertThat(DocTemplateGridJoin.onlyFeedsJoin(helpersOnly)).isTrue();

        List<DocTemplateFieldConfigDto> withPrinted = new ArrayList<>(helpersOnly);
        withPrinted.add(field("${HS_TEN}", "ATTACH_NOTE", null, null));
        assertThat(DocTemplateGridJoin.onlyFeedsJoin(withPrinted)).isFalse();
        assertThat(DocTemplateGridJoin.onlyFeedsJoin(List.of(field("${HS_SO}", "ATTACH_DOC_NO", null, null)))).isFalse();
    }
}
