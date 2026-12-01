package com.fis.configengine.service.quality;

import com.fis.configengine.service.impl.TestApDomain;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Loại hàng / nhóm hàng của biên bản chất lượng đọc từ AP_DOMAIN, không còn GAO/THOC/MUOI trong code. */
class QualityGoodsKindsTest {

    private final QualityGoodsKinds kinds = new QualityGoodsKinds(new TestApDomain()
            .add("BBBGHS_GOODS_KIND", "GAO", "Gạo", null).add("BBBGHS_GOODS_KIND", "THOC", "Thóc", null)
            .add("BBBGHS_GOODS_KIND", "MUOI", "Muối", null).add("BBBGHS_GOODS_KIND", "VT", "Vật tư - Thiết bị", null)
            .add("BBBGHS_FOOD_KIND", "GAO", null, null).add("BBBGHS_FOOD_KIND", "THOC", null, null)
            .add("BBBGHS_FOOD_KIND", "MUOI", null, null)
            .add("BBBGHS_CERT_LABEL", "THOC", null, "Chứng thư giám định")
            .add("GOODS_GROUP_NAME_WORDS", "LT", "Gạo (Thóc)", "gạo,gao,thóc,thoc")
            .add("GOODS_GROUP_NAME_WORDS", "MUOI", "Muối", "Muối,muoi"));

    @Test
    void storedFoodKindWinsOverTheName() {
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Gạo", "GOODS_CATEGORY", "THOC"))).isEqualTo("THOC");
    }

    @Test
    void kindIsInferredFromTheAccentlessNameOnlyForFoodKinds() {
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Thóc tẻ hạt dài"))).isEqualTo("THOC");
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Muoi lot", "GOODS_CATEGORY", "VT"))).isEqualTo("MUOI");
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Máy bơm"))).isEmpty();
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Máy bơm", "GOODS_CATEGORY", "VT"))).isEqualTo("VT");
        assertThat(kinds.handoverGoodsKind(Map.of("GOODS_NAME", "Gạoxyz"))).isEmpty();
    }

    @Test
    void emptyCatalogInfersNothing() {
        assertThat(new QualityGoodsKinds(new TestApDomain()).handoverGoodsKind(Map.of("GOODS_NAME", "Gạo"))).isEmpty();
    }

    @Test
    void printLabelsFollowTheCatalogWithTextDefaults() {
        assertThat(kinds.sampleName("GAO")).isEqualTo("gạo");
        assertThat(kinds.sampleName("MUOI")).isEqualTo("muối");
        assertThat(kinds.sampleName("")).isEqualTo("hàng");
        assertThat(kinds.certLabel("THOC")).isEqualTo("Chứng thư giám định");
        assertThat(kinds.certLabel("GAO")).isEqualTo("Chứng thư giám định, Giấy xác nhận an toàn thực phẩm");
        assertThat(kinds.label("MUOI")).isEqualTo("Muối");
        assertThat(kinds.groupLabel("MUOI")).isEqualTo("Muối");
        assertThat(kinds.groupLabel("LT")).isEqualTo("Gạo (Thóc)");
        assertThat(kinds.groupLabel(null)).isEqualTo("Gạo (Thóc)");
    }

    @Test
    void goodsNameWordsAreLowerCaseNfcAndEmptyForUnknownGroup() {
        assertThat(kinds.goodsNameWords("LT")).containsExactly("gạo", "gao", "thóc", "thoc");
        assertThat(kinds.goodsNameWords("muoi")).containsExactly("muối", "muoi");
        assertThat(kinds.goodsNameWords("VT")).isEmpty();
        assertThat(kinds.goodsNameWords(null)).isEmpty();
    }
}
