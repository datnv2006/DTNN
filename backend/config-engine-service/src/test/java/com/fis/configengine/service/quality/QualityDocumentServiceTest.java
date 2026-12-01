package com.fis.configengine.service.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.*;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class QualityDocumentServiceTest {
    private final NamedParameterJdbcTemplate jdbc=mock(NamedParameterJdbcTemplate.class);
    /** Danh mục đã seed cho DEV: loại hàng BBBGHS_GOODS_KIND, dòng chữ chứng thư, tên hàng theo nhóm. */
    private final QualityGoodsKinds goodsKinds=new QualityGoodsKinds(new com.fis.configengine.service.impl.TestApDomain()
            .add("BBBGHS_GOODS_KIND","GAO","Gạo",null).add("BBBGHS_GOODS_KIND","THOC","Thóc",null)
            .add("BBBGHS_GOODS_KIND","MUOI","Muối",null).add("BBBGHS_GOODS_KIND","VT","Vật tư - Thiết bị",null)
            .add("BBBGHS_FOOD_KIND","GAO",null,null).add("BBBGHS_FOOD_KIND","THOC",null,null).add("BBBGHS_FOOD_KIND","MUOI",null,null)
            .add("BBBGHS_CERT_LABEL","THOC",null,"Chứng thư giám định")
            .add("GOODS_GROUP_NAME_WORDS","LT","Gạo (Thóc)","gạo,gao,thóc,thoc")
            .add("GOODS_GROUP_NAME_WORDS","MUOI","Muối","muối,muoi"));
    private final QualityDocumentService service=new QualityDocumentService(new ObjectMapper(),jdbc,goodsKinds,
            new com.fis.configengine.service.impl.TestExecConfig().set("full-stock-doc-types","BBNDK_CL"));
    private static DocTypeConfigDto config(String kind) {
        var config=new DocTypeConfigDto(); var rule=new DocFieldRuleConfigDto();
        rule.setRuleKind("QUALITY_POLICY");rule.setRuleParam("{\"kind\":\""+kind+"\",\"processKey\":\"quality-test\"}");
        config.setRules(List.of(rule));return config;
    }
    private static Map<String,String> location() {
        return new LinkedHashMap<>(Map.of("WAREHOUSE_ID","10","STOREHOUSE_ID","11","COMPARTMENT_ID","12","LOT_ID","13"));
    }
    @Test void unconfiguredDocumentsAreUnaffected() {
        var dto=new DocHeaderDto(); service.normalize(new DocTypeConfigDto(),dto); service.validate(new DocTypeConfigDto(),dto);
        assertThat(dto.getAttrs()).isNull();verifyNoInteractions(jdbc);
    }
    @Test void labKeepsIssueDateSeparateFromSamplingDate() {
        var dto = new DocHeaderDto();
        dto.setAttrs(new LinkedHashMap<>(Map.of("DOC_DATE", "2026-10-29", "SAMPLING_DATE", "2026-10-20")));
        service.normalize(config("LAB"), dto);
        assertThat(dto.getAttrs()).containsEntry("DOC_DATE", "2026-10-29")
                .containsEntry("SAMPLING_DATE", "2026-10-20");
        var printAttrs = new LinkedHashMap<>(dto.getAttrs());
        service.preparePrint(config("LAB"), printAttrs, new LinkedHashMap<>(), Map.of());
        assertThat(printAttrs).containsEntry("PRINT_DOC_DATE", "ngày 29 tháng 10 năm 2026");
    }

    @Test void labDoesNotReplaceClearedIssueDateWithSamplingDate() {
        var dto = new DocHeaderDto();
        dto.setAttrs(new LinkedHashMap<>(Map.of("DOC_DATE", "", "SAMPLING_DATE", "2026-10-20")));
        service.normalize(config("LAB"), dto);
        assertThat(dto.getAttrs()).containsEntry("DOC_DATE", "");
    }
    @Test void policyFailsClosedForMalformedConfiguration() {
        var config=config("LAB");config.getRules().get(0).setRuleParam("{}");
        assertThatThrownBy(()->service.policy(config)).isInstanceOf(ValidationException.class);
    }
    @Test void parentWarehouseSelectionCannotBypassRequiredLot() {
        var dto=new DocHeaderDto();dto.setAttrs(Map.of("WAREHOUSE_ID","10","INSPECTION_KIND","1"));
        var config=config("LAB");
        assertThatThrownBy(()->service.validate(config,dto)).isInstanceOf(ValidationException.class).hasMessageContaining("đến cấp Lô");
    }
    @Test void lotDirectlyUnderBuildingCanBeSavedWithoutCompartment() {
        var dto=new DocHeaderDto();dto.setAttrs(new LinkedHashMap<>(Map.of("WAREHOUSE_ID","10","STOREHOUSE_ID","11","LOT_ID","13")));
        service.validate(config("HANDOVER"),dto);
    }
    @Test void completeFourLevelLocationCanBeSavedWithoutContract() {
        var dto=new DocHeaderDto();dto.setAttrs(location());
        dto.getAttrs().put("INSPECTION_KIND","1");
        service.validate(config("LAB"),dto);verifyNoInteractions(jdbc);
    }
    @Test void emptyManualRowsDoNotCountAndManualConclusionIsPreserved() {
        var a=new LinkedHashMap<>(Map.of("CRITERIA_BASIS","CONTRACT","CONCLUSION_MANUAL","1","CONCLUSION","0"));
        Map<String,List<Map<String,String>>> rows=Map.of("CRITERIA_SENSORY",List.of(Map.of(),Map.of("UOM","kg")),
                "CRITERIA_TECH",List.of(Map.of("CRITERIA_NAME","Độ ẩm","CRITERIA_RESULT","1")));
        QualityDocumentService.summarize(a,rows);
        assertThat(a).containsEntry("PKNCL_CRITERIA_TOTAL","1").containsEntry("PKNCL_CRITERIA_FAILED","1")
                .containsEntry("RESULT","1").containsEntry("CONCLUSION","0");
    }
    @Test void unansweredCriteriaDoNotImplyPassingConclusion() {
        var a=new LinkedHashMap<>(Map.of("CRITERIA_BASIS","STANDARD"));
        QualityDocumentService.summarize(a,Map.of("CRITERIA",List.of(Map.of("QUALITY_CRITERIA_ID","4"))));
        assertThat(a).containsEntry("CONCLUSION","").containsEntry("PKNCL_CRITERIA_TOTAL","1");
    }
    @Test void oneFailureDeterminesAutomaticConclusion() {
        var a=new LinkedHashMap<>(Map.of("CRITERIA_BASIS","STANDARD"));
        QualityDocumentService.summarize(a,Map.of("CRITERIA",List.of(Map.of("CRITERIA_RESULT","0"),Map.of("CRITERIA_RESULT","1"))));
        assertThat(a).containsEntry("CONCLUSION","1").containsEntry("PKNCL_CRITERIA_DONE","2");
    }
    @Test void qualityBoundsIncludeEndpointsAndAcceptDecimalComma() {
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","MAX","RULE_MAX",5),"5,0")).isEqualTo("0");
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","MIN","RULE_MIN",97),"96.9")).isEqualTo("1");
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","RANGE","RULE_MIN",1,"RULE_MAX",3),"3")).isEqualTo("0");
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","PM","RULE_BASE",10,"RULE_TOL",1),"11.01")).isEqualTo("1");
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","EQ","RULE_VAL",2),"2.0")).isEqualTo("0");
    }
    @Test void criterionWithoutRuleIsAssessedFromItsBoundRequirement() {
        Map<String,Object> moisture=new HashMap<>(Map.of("REQUIREMENT","≤ 14"));moisture.put("RULE_TYPE",null);
        assertThat(QualityDocumentService.evaluateCriterion(moisture,"13")).isEqualTo("0");
        assertThat(QualityDocumentService.evaluateCriterion(moisture,"14")).isEqualTo("0");
        assertThat(QualityDocumentService.evaluateCriterion(moisture,"14,01")).isEqualTo("1");
        // mã 0/1 của nút cảm quan không còn được hiểu là Đạt/Không đạt — là số đo
        assertThat(QualityDocumentService.evaluateCriterion(moisture,"1")).isEqualTo("0");
        assertThatThrownBy(()->QualityDocumentService.evaluateCriterion(moisture,"abc"))
                .isInstanceOf(ValidationException.class).hasMessage("Kết quả thực tế phải là số hợp lệ.");
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("REQUIREMENT",">= 97,5"),"97.4")).isEqualTo("1");
        // Yêu cầu chữ (không có mức số) vẫn chấm Đạt/Không đạt như cảm quan
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("REQUIREMENT","Màu trắng đặc trưng"),"0")).isEqualTo("0");
    }
    @Test void invalidSensoryAndNumericResultsCannotPass() {
        assertThat(QualityDocumentService.evaluateCriterion(Map.of("RULE_TYPE","ENUM"),"Không đạt")).isEqualTo("1");
        Map<String,Object> enumRule=Map.of("RULE_TYPE","ENUM");
        Map<String,Object> maxRule=Map.of("RULE_TYPE","MAX","RULE_MAX",5);
        assertThatThrownBy(()->QualityDocumentService.evaluateCriterion(enumRule,"abc")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(()->QualityDocumentService.evaluateCriterion(maxRule,"abc")).isInstanceOf(ValidationException.class);
    }
    @Test void certificateAlreadyIssuedInRegisterIsBlocked() {
        var dto=new DocHeaderDto();dto.setAttrs(location());dto.setGridAttrs(Map.of("ATTACH_DOC",List.of(Map.of("ATTACH_DOC_TYPE","CHUNG_THU_GD","ATTACH_DOC_NO","CT-01"))));
        when(jdbc.queryForList(anyString(),anyMap())).thenReturn(List.of(Map.of("WAREHOUSE_NAME","Kho A")));
        assertThatThrownBy(()->service.validate(config("HANDOVER"),dto)).hasMessageContaining("Quản lý chứng thư").hasMessageContaining("Kho A");
    }
    /** Loại chứng từ theo DOCUMENT_TYPE (sheet 02/11): 0 Chứng thư giám định, 1 GCN ATTP bị chặn trùng; 2 Khác không tra sổ. */
    @Test void newDocumentTypeCodesAreCheckedAgainstRegisterButOtherIsNot() {
        when(jdbc.queryForList(anyString(),anyMap())).thenReturn(List.of(Map.of("WAREHOUSE_NAME","Kho A")));
        for(String code:List.of("0","1")) {
            var dto=new DocHeaderDto();dto.setAttrs(location());
            dto.setGridAttrs(Map.of("ATTACH_DOC",List.of(Map.of("ATTACH_DOC_TYPE",code,"ATTACH_DOC_NO","CT-01"))));
            assertThatThrownBy(()->service.validate(config("HANDOVER"),dto)).hasMessageContaining("Quản lý chứng thư");
        }
        var other=new DocHeaderDto();other.setAttrs(location());
        other.setGridAttrs(Map.of("ATTACH_DOC",List.of(Map.of("ATTACH_DOC_TYPE","2","ATTACH_DOC_NO","CT-01"))));
        org.assertj.core.api.Assertions.assertThatCode(()->service.validate(config("HANDOVER"),other)).doesNotThrowAnyException();
    }
    @Test void labCarrierLooksUpOnlyTheDocTypesNamedByTheExecutionConfig() {
        // Khoá cũ fullStockDocTypes còn trong luật (trước pha 2) bị bỏ qua: loại lấy từ DOC_EXECUTION_CONFIG full-stock-doc-types.
        var rule=new DocFieldRuleConfigDto(); rule.setRuleKind("QUALITY_POLICY");
        rule.setRuleParam("{\"kind\":\"LAB\",\"processKey\":\"quality-test\",\"fullStockDocTypes\":[\"KHAC\"]}");
        var config=new DocTypeConfigDto(); config.setRules(List.of(rule));
        assertThat(service.policy(config).kind()).isEqualTo("LAB");
        var attrs=new LinkedHashMap<>(location());
        attrs.put("INSPECTION_KIND","1"); attrs.put("LOT_FULL_DATE","2026-10-01");
        var dto=new DocHeaderDto(); dto.setAttrs(attrs);
        when(jdbc.queryForList(anyString(),anyMap(),eq(Long.class))).thenReturn(List.of(77L));
        assertThat(service.carrierId(config,dto)).contains(77L);
        var captor=org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(jdbc).queryForList(contains("IN (:fullStockTypes)"),captor.capture(),eq(Long.class));
        assertThat(captor.getValue()).containsEntry("fullStockTypes",List.of("BBNDK_CL"));
    }
    @Test void flagOnlyQualityPolicyWithoutKindIsNotAQualityPolicyAndDoesNotBreak() {
        var flags=new DocFieldRuleConfigDto(); flags.setRuleKind("QUALITY_POLICY"); flags.setRuleParam("{\"labStyle\":true,\"inlineErrors\":true}");
        var config=new DocTypeConfigDto(); config.setRules(List.of(flags));
        assertThat(service.policy(config)).isNull();
        var lab=new DocFieldRuleConfigDto(); lab.setRuleKind("QUALITY_POLICY"); lab.setRuleParam("{\"kind\":\"LAB\",\"processKey\":\"p\"}");
        config.setRules(List.of(flags,lab));
        assertThat(service.policy(config).lab()).isTrue();
        var bad=new DocFieldRuleConfigDto(); bad.setRuleKind("QUALITY_POLICY"); bad.setRuleParam("{\"kind\":\"X\",\"processKey\":\"p\"}");
        config.setRules(List.of(bad));
        assertThatThrownBy(()->service.policy(config)).isInstanceOf(ValidationException.class);
    }
    @Test void kindlessQualityPolicyAcceptsOnlyTheKnownFlagsAndMistypedKindIsRejected() {
        var config=new DocTypeConfigDto();
        for (String json : List.of("{\"labStile\":true}", "{\"kind\":\"\",\"labStyle\":true,\"extra\":1}", "{\"labStyle\":\"yes\"}", "{}")) {
            var rule=new DocFieldRuleConfigDto(); rule.setRuleKind("QUALITY_POLICY"); rule.setRuleParam(json);
            config.setRules(List.of(rule));
            assertThatThrownBy(()->service.policy(config)).as(json).isInstanceOf(ValidationException.class);
        }
        var typo=new DocFieldRuleConfigDto(); typo.setRuleKind("QUALITY_POLICY"); typo.setRuleParam("{\"kind\":\"LAP\",\"processKey\":\"p\"}");
        config.setRules(List.of(typo));
        assertThatThrownBy(()->service.policy(config)).isInstanceOf(ValidationException.class);
        var ok=new DocFieldRuleConfigDto(); ok.setRuleKind("QUALITY_POLICY"); ok.setRuleParam("{\"labStyle\":true,\"vtPrototype\":false,\"handoverRowActions\":true,\"submitSignPin\":true}");
        config.setRules(List.of(ok));
        assertThat(service.policy(config)).isNull();
    }
    @Test void labWithoutFullStockDocTypesHasNoCarrier() {
        var noTypes=new QualityDocumentService(new ObjectMapper(),jdbc,goodsKinds,new com.fis.configengine.service.impl.TestExecConfig());
        var dto=new DocHeaderDto(); dto.setAttrs(new LinkedHashMap<>(Map.of("INSPECTION_KIND","1")));
        assertThat(noTypes.carrierId(config("LAB"),dto)).isEmpty();
        verifyNoInteractions(jdbc);
    }
    @Test void oldStockAndPeriodicFormsDoNotRequireAnImportCarrier() {
        var dto=new DocHeaderDto();dto.setAttrs(new LinkedHashMap<>(location()));dto.getAttrs().put("INSPECTION_KIND","2");
        assertThat(service.carrierId(config("LAB"),dto)).isEmpty();verifyNoInteractions(jdbc);
    }
    @Test void previewWithEmptyFormDoesNotValidateOrInventSignatures() {
        var a=new LinkedHashMap<String,String>();var grids=new LinkedHashMap<String,Map<Integer,Map<String,String>>>();
        service.preparePrint(config("LAB"),a,grids,Map.of());
        assertThat(grids.get("PRINT_CRITERIA").get(1)).containsEntry("PRINT_LABEL","Chưa có chỉ tiêu chất lượng.");
        assertThat(a).doesNotContainKey("PRINT_MARK_LAB_TECH");
    }
    @Test void handoverPreviewWithoutMembersPrintsPlaceholderRow() {
        var grids=new LinkedHashMap<String,Map<Integer,Map<String,String>>>();
        service.preparePrint(config("HANDOVER"),new LinkedHashMap<>(),grids,Map.of());
        assertThat(grids.get("PRINT_MEMBERS").get(1)).containsEntry("PRINT_MEMBER_NAME","……").containsEntry("PRINT_MEMBER_POSITION","……");
    }
    @Test void printedQuantityUsesVietnameseGroupingWithoutChangingTheStoredNumber() {
        var attrs=new LinkedHashMap<>(Map.of("STORED_QTY","25000.5"));
        service.preparePrint(config("LAB"),attrs,new LinkedHashMap<>(),Map.of());
        assertThat(attrs).containsEntry("STORED_QTY","25000.5").containsEntry("PRINT_STORED_QTY","25.000,5");
    }
    @Test void labTitleAndQuantityLabelFollowGoodsNameAndFallBackToRiceOrPaddy() {
        var rice=new LinkedHashMap<>(Map.of("GOODS_NAME","Gạo tẻ"));
        service.preparePrint(config("LAB"),rice,new LinkedHashMap<>(),Map.of());
        assertThat(rice).containsEntry("PRINT_GOODS_NAME"," GẠO").containsEntry("PRINT_QTY_GOODS","gạo");
        var paddy=new LinkedHashMap<>(Map.of("GOODS_NAME","Thóc tẻ hạt dài"));
        service.preparePrint(config("LAB"),paddy,new LinkedHashMap<>(),Map.of());
        assertThat(paddy).containsEntry("PRINT_GOODS_NAME"," THÓC").containsEntry("PRINT_QTY_GOODS","thóc");
        var unknown=new LinkedHashMap<String,String>();
        service.preparePrint(config("LAB"),unknown,new LinkedHashMap<>(),Map.of());
        assertThat(unknown).containsEntry("PRINT_GOODS_NAME"," GẠO (THÓC)").containsEntry("PRINT_QTY_GOODS","gạo (thóc)");
    }
    @Test void printPlaceUsesProvinceFromCommaOrDashDelimitedWarehouseAddress() {
        assertThat(QualityDocumentService.provinceFromAddress("Thôn 2 - Phụng Thượng - Phúc Thọ - Hà Nội")).isEqualTo("Hà Nội");
        assertThat(QualityDocumentService.provinceFromAddress("Điểm kho ABC, TP Hải Phòng")).isEqualTo("Hải Phòng");
    }

    @Test void exportRestoresMissingFoodKindFromSavedNameWithoutMutatingTheRecord() {
        var attrs = Map.of("GOODS_NAME", "Thóc tẻ hạt dài - Hè Thu - 2026");
        assertThat(service.exportAttrs(config("HANDOVER"), attrs, Map.of())).containsEntry("GOODS_CATEGORY", "THOC");
        assertThat(attrs).doesNotContainKey("GOODS_CATEGORY");
        assertThat(goodsKinds.handoverGoodsKind(Map.of("GOODS_NAME", "Muoi lot", "GOODS_CATEGORY", "VT"))).isEqualTo("MUOI");
        assertThat(goodsKinds.handoverGoodsKind(Map.of("GOODS_NAME", "Máy bơm"))).isEmpty();
        assertThat(goodsKinds.handoverGoodsKind(Map.of("GOODS_NAME", "Gạo", "GOODS_CATEGORY", "THOC"))).isEqualTo("THOC");
    }

    @Test void onlyThreeDistinctCompletedSignaturesCountAsFullySignedHandover() {
        var first = DocSignatureDto.builder().signRole("BBBGHSO_k1").signResult("SIGNED").signedAt(java.time.LocalDateTime.now()).build();
        var second = DocSignatureDto.builder().signRole("BBBGHSO_k2").signResult("SIGNED").signedAt(java.time.LocalDateTime.now()).build();
        var third = DocSignatureDto.builder().signRole("BBBGHSO_k3").signResult("SIGNED").signedAt(java.time.LocalDateTime.now()).build();
        assertThat(QualityDocumentValues.hasThreeHandoverSignatures(List.of(first, second))).isFalse();
        assertThat(QualityDocumentValues.hasThreeHandoverSignatures(List.of(first, second, second))).isFalse();
        assertThat(QualityDocumentValues.hasThreeHandoverSignatures(List.of(first, second, third))).isTrue();
        third.setSignResult("REJECTED");
        assertThat(QualityDocumentValues.hasThreeHandoverSignatures(List.of(first, second, third))).isFalse();
    }
}
