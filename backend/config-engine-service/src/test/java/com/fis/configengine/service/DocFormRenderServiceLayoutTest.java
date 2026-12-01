package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocFormGridRenderDto;
import com.fis.configengine.dto.DocFormLookupRenderDto;
import com.fis.configengine.entity.DocTypeLookup;
import com.fis.configengine.entity.DocTypeLookupMap;
import com.fis.configengine.dto.DocFormRenderDto;
import com.fis.configengine.dto.DocFormSectionRenderDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.entity.DocTypeSection;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocFieldRuleRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeLookupMapRepository;
import com.fis.configengine.repository.DocTypeLookupRepository;
import com.fis.configengine.repository.DocTypeSectionRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Optional;
import com.fis.configengine.service.impl.DocExecutionStatusService;
import com.fis.configengine.service.approval.DocSignPermission;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Response dựng form phải mang đúng số cột (colCount) và thứ tự (sortOrder) đã cấu hình ở tab
 * "Khối trên form" — gồm cả vị trí của lưới xen giữa các khối trường.
 */
class DocFormRenderServiceLayoutTest {

    private static final long DOC_TYPE_ID = 1L;

    private DocTypeRepository docTypeRepo;
    private DocTypeFieldRepository fieldRepo;
    private DocTypeSectionRepository sectionRepo;
    private DocTypeGridRepository gridRepo;
    private DocFieldRuleRepository ruleRepo;
    private DocTypeLookupRepository lookupRepo;
    private DocTypeLookupMapRepository lookupMapRepo;
    private DocFormRenderService service;
    private DocHeaderRepository headerRepo;
    private DocWorkflowSupport workflow;

    @BeforeEach
    void setUp() {
        docTypeRepo = mock(DocTypeRepository.class);
        fieldRepo = mock(DocTypeFieldRepository.class);
        sectionRepo = mock(DocTypeSectionRepository.class);
        gridRepo = mock(DocTypeGridRepository.class);
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        ruleRepo = mock(DocFieldRuleRepository.class);

        when(docTypeRepo.findByCodeIgnoreCase(any()))
                .thenReturn(Optional.of(DocType.builder().docTypeId(DOC_TYPE_ID).code("BBBGHSO").build()));
        lookupRepo = mock(DocTypeLookupRepository.class);
        lookupMapRepo = mock(DocTypeLookupMapRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(List.of());
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of());

        headerRepo = mock(DocHeaderRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        service = new DocFormRenderService(docTypeRepo, mock(DocExecutionStatusService.class), mock(DocSignPermission.class),
                fieldRepo, sectionRepo, gridRepo, keyRepo, ruleRepo, headerRepo,
                workflow, mock(MessageHelper.class), mock(DocTypePolicyService.class),
                lookupRepo, lookupMapRepo, mock(DocConfiguredAccessService.class));
    }

    private static DocTypeSection section(String code, int sort, String kind, String gridKey, Integer cols) {
        return DocTypeSection.builder().docTypeId(DOC_TYPE_ID).sectionCode(code).name(code).sortOrder(sort)
                .kind(kind).gridKey(gridKey).colCount(cols).status(1).build();
    }

    private static DocTypeField field(long id, String key, String sectionCode, int sort) {
        return DocTypeField.builder().docTypeFieldId(id).docTypeId(DOC_TYPE_ID).fieldKey(key)
                .sectionCode(sectionCode).sortOrder(sort).colSpan(1).widget("INPUT").status(1).build();
    }

    @Test
    void legacyHandoverFormRestoresLocationAndFoodKindWithoutChangingStoredAttrs() {
        var header = com.fis.configengine.entity.DocHeader.builder().docHeaderId(1639L)
                .docTypeCode("BBBGHSO").approvalStatus("DuThao").build();
        var attrs = java.util.Map.of("LOT_ID", "221", "GOODS_NAME", "Thóc tẻ hạt dài");
        when(headerRepo.findById(1639L)).thenReturn(Optional.of(header));
        when(workflow.getAttrs(header)).thenReturn(attrs);
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "QUALITY_LOCATION_ID", "INFO", 1), field(2, "GOODS_CATEGORY", "INFO", 2)));
        // Biên bản bàn giao hồ sơ nhận diện bằng QUALITY_POLICY kind HANDOVER (không còn theo mã BBBGHSO)
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of(com.fis.configengine.entity.DocFieldRule.builder()
                .docTypeFieldId(1L).ruleKind("QUALITY_POLICY").status(1)
                .ruleParam("{\"kind\":\"HANDOVER\",\"processKey\":\"QLCL_HANDOVER\"}").build()));
        var goodsKinds = new com.fis.configengine.service.quality.QualityGoodsKinds(
                new com.fis.configengine.service.impl.TestApDomain()
                        .add("BBBGHS_FOOD_KIND", "THOC", null, null).add("BBBGHS_GOODS_KIND", "THOC", "Thóc", null));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "goodsKinds", goodsKinds);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "qualityDocuments",
                new com.fis.configengine.service.quality.QualityDocumentService(
                        new com.fasterxml.jackson.databind.ObjectMapper(),
                        mock(org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate.class), goodsKinds,
                        new com.fis.configengine.service.impl.TestExecConfig()));
        DocFormRenderDto rendered = service.renderForm("BBBGHSO", 1639L, null);
        assertEquals("221", rendered.getFields().stream().filter(f -> "QUALITY_LOCATION_ID".equals(f.getFieldKey())).findFirst().orElseThrow().getValue());
        assertEquals("THOC", rendered.getFields().stream().filter(f -> "GOODS_CATEGORY".equals(f.getFieldKey())).findFirst().orElseThrow().getValue());
        assertEquals(2, attrs.size());
    }

    @Test
    void sectionsCarryColCountAndSortOrderAndGridCarriesItsPosition() {
        // Cấu hình: S01 (1 cột) -> lưới G1 -> S05 (3 cột). Trường xuất hiện theo thứ tự "ngược".
        DocTypeSection infoSection = section("S01_INFO", 1, "FIELDS", null, 1);
        infoSection.setVisibleWhen("METHOD = 'NHAP'");
        DocTypeSection gridSection = section("S02_GRID", 2, "GRID", "G1", 1);
        gridSection.setVisibleWhen("GOODS_CLASS = 'VT'");
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                section("S05_CONCLUSION", 5, "FIELDS", null, 3),
                gridSection,
                infoSection));
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "CONCLUSION", "S05_CONCLUSION", 1),
                field(2, "CONTRACT_NO", "S01_INFO", 2)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(9L).docTypeId(DOC_TYPE_ID).gridKey("G1").name("Lưới 1")
                        .status(1).build()));

        DocFormRenderDto out = service.renderForm("BBBGHSO", null, null);

        List<DocFormSectionRenderDto> sections = out.getSections();
        assertEquals(List.of("S01_INFO", "S02_GRID", "S05_CONCLUSION"),
                sections.stream().map(DocFormSectionRenderDto::getSectionCode).toList(),
                "khối phải theo SORT_ORDER cấu hình, không theo thứ tự trường; khối chỉ chứa lưới cũng có mặt");
        assertEquals(1, sections.get(0).getColCount());
        assertEquals(3, sections.get(2).getColCount());
        assertEquals(1, sections.get(0).getSortOrder());
        assertEquals(5, sections.get(2).getSortOrder());
        assertEquals("METHOD = 'NHAP'", sections.get(0).getVisibleWhen());

        DocFormGridRenderDto grid = out.getGrids().get(0);
        assertEquals(2, grid.getSortOrder(), "lưới phải mang SORT_ORDER của khối GRID để xen đúng chỗ");
        assertEquals("GOODS_CLASS = 'VT'", grid.getVisibleWhen());
        assertEquals("S02_GRID", grid.getSectionCode(), "dữ liệu chưa có DOC_TYPE_GRID.SECTION_CODE lùi về khối KIND=GRID");
    }

    @Test
    void oneSectionHoldsFieldsAndSeveralGrids() {
        // 29/10: khối QUALITY = thanh tổng hợp (trường) + 2 lưới; lưới gắn khối qua DOC_TYPE_GRID.SECTION_CODE
        DocTypeSection quality = section("QUALITY", 3, "FIELDS", null, 2);
        quality.setVisibleWhen("CRITERIA_BASIS = 'STANDARD'");
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(section("INFO", 1, "FIELDS", null, 2), quality));
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "CONTRACT_NO", "INFO", 1), field(2, "CRITERIA_SUMMARY", "QUALITY", 1)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(8L).docTypeId(DOC_TYPE_ID).gridKey("TECH").name("Kỹ thuật")
                        .sectionCode("quality").sortOrder(3).status(1).build(),
                DocTypeGrid.builder().docTypeGridId(9L).docTypeId(DOC_TYPE_ID).gridKey("CRITERIA").name("Chỉ tiêu")
                        .sectionCode("QUALITY").sortOrder(2).groupByField("CRITERIA_GROUP").status(1).build()));

        DocFormRenderDto out = service.renderForm("PKTCL", null, null);

        assertEquals(List.of("INFO", "QUALITY"),
                out.getSections().stream().map(DocFormSectionRenderDto::getSectionCode).toList());
        for (DocFormGridRenderDto g : out.getGrids()) {
            assertEquals("QUALITY", g.getSectionCode());
            assertEquals(3, g.getSortOrder(), "vị trí khối");
            assertEquals("CRITERIA_BASIS = 'STANDARD'", g.getVisibleWhen(), "lưới ẩn/hiện theo khối chứa nó");
        }
        DocFormGridRenderDto criteria = out.getGrids().get(1);
        assertEquals(2, criteria.getOrderInSection());
        assertEquals("CRITERIA_GROUP", criteria.getGroupByField());
    }

    @Test
    void gridOwnVisibleWhenIsAndedWithItsSection() {
        // PKTCL: một khối gom lưới Quy chuẩn và lưới Hợp đồng — mỗi lưới có điều kiện riêng
        DocTypeSection quality = section("QUALITY", 2, "FIELDS", null, 2);
        quality.setVisibleWhen("GOODS_CLASS = 'LT'");
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(quality, section("PLAIN", 3, "FIELDS", null, 2)));
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(1L).docTypeId(DOC_TYPE_ID).gridKey("CRITERIA").sectionCode("QUALITY")
                        .visibleWhen("CRITERIA_BASIS != 'CONTRACT'").status(1).build(),
                DocTypeGrid.builder().docTypeGridId(2L).docTypeId(DOC_TYPE_ID).gridKey("TECH").sectionCode("PLAIN")
                        .visibleWhen("CRITERIA_BASIS = 'CONTRACT'").status(1).build(),
                DocTypeGrid.builder().docTypeGridId(3L).docTypeId(DOC_TYPE_ID).gridKey("ANY").sectionCode("QUALITY").status(1).build()));

        List<DocFormGridRenderDto> grids = service.renderForm("PKTCL", null, null).getGrids();

        assertEquals("(GOODS_CLASS = 'LT') AND (CRITERIA_BASIS != 'CONTRACT')", grids.get(0).getVisibleWhen());
        assertEquals("CRITERIA_BASIS = 'CONTRACT'", grids.get(1).getVisibleWhen(), "khối không điều kiện ⇒ chỉ điều kiện lưới");
        assertEquals("GOODS_CLASS = 'LT'", grids.get(2).getVisibleWhen(), "lưới không điều kiện ⇒ theo khối");
    }

    @Test
    void gridSectionCodeWinsOverLegacyGridSection() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                section("OLD_GRID", 1, "GRID", "G1", 1), section("NEW", 4, "FIELDS", null, 2)));
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(9L).docTypeId(DOC_TYPE_ID).gridKey("G1").sectionCode("NEW").status(1).build()));

        DocFormGridRenderDto grid = service.renderForm("PKTCL", null, null).getGrids().get(0);

        assertEquals("NEW", grid.getSectionCode());
        assertEquals(4, grid.getSortOrder());
    }

    @Test
    void gridWithoutGridSectionHasNoSortOrderInsteadOfFailing() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID))
                .thenReturn(List.of(section("S01_INFO", 1, "FIELDS", null, 2)));
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(field(1, "A", "S01_INFO", 1)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(9L).docTypeId(DOC_TYPE_ID).gridKey("G1").status(1).build()));

        DocFormRenderDto out = service.renderForm("BBBGHSO", null, null);

        assertNull(out.getGrids().get(0).getSortOrder());
        assertEquals(2, out.getSections().get(0).getColCount());
    }

    @Test
    void lookupsExposeTriggerAndFillFieldsButNeverEndpointOrJsonPath() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "CONTRACT_NO", "S01", 1),
                field(2, "GOODS_NAME", "S01", 2),
                field(3, "SUPPLIER", "S01", 3)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(lookupRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                lookup(10L, "CONTRACT_NO", 1),
                lookup(11L, "NOT_ON_FORM", 1),
                lookup(12L, "SUPPLIER", 0),
                lookup(13L, "GOODS_NAME", 1)));
        when(lookupMapRepo.findByDocTypeLookupIdIn(any())).thenReturn(List.of(
                lookupMap(10L, "$.b", "SUPPLIER", 2, 1),
                lookupMap(10L, "$.a", "GOODS_NAME", 1, 1),
                lookupMap(10L, "$.c", "GONE_FROM_FORM", 3, 1),
                lookupMap(10L, "$.d", "SUPPLIER", 4, 0),
                lookupMap(11L, "$.x", "GOODS_NAME", 1, 1)));

        List<DocFormLookupRenderDto> lookups = service.renderForm("BBBGHSO", null, null).getLookups();

        assertEquals(1, lookups.size(), "chỉ giữ cấu hình hiệu lực, có trường kích hoạt trên form và còn ô để điền");
        DocFormLookupRenderDto l = lookups.get(0);
        assertEquals("CONTRACT_NO", l.getTriggerField());
        assertEquals("REFETCH", l.getOnEditMode());
        assertEquals("OVERWRITE", l.getFillMode());
        assertEquals(List.of("GOODS_NAME", "SUPPLIER"), l.getFillFields(),
                "ô điền theo SORT_ORDER, bỏ ánh xạ hết hiệu lực và ô không còn trên form");
    }

    @Test
    void applyWhenComesFromReservedMapRowAndIsNeverAFillField() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "LOT_ID", "S01", 1),
                field(2, "GOODS_NAME", "S01", 2)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(lookupRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(lookup(10L, "LOT_ID", 1)));
        when(lookupMapRepo.findByDocTypeLookupIdIn(any())).thenReturn(List.of(
                lookupMap(10L, "$.data.goodsName", "GOODS_NAME", 1, 1),
                lookupMap(10L, "INSPECTION_KIND <> '0'", DocTypeLookupMap.APPLY_WHEN_KEY, 0, 1)));

        DocFormLookupRenderDto l = service.renderForm("PKTCL", null, null).getLookups().get(0);

        assertEquals("INSPECTION_KIND <> '0'", l.getApplyWhen());
        assertEquals(List.of("GOODS_NAME"), l.getFillFields(), "dòng điều kiện không phải ô điền");
    }

    @Test
    void noLookupConfigYieldsEmptyListNotNull() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(field(1, "A", "S01", 1)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(lookupRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());

        assertEquals(List.of(), service.renderForm("BBBGHSO", null, null).getLookups());
    }

    @Test
    void conditionalRequiredRuleDoesNotMarkFieldRequiredUnconditionally() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                field(1, "ALWAYS", "S01", 1),
                field(2, "ONLY_WHEN_KIND", "S01", 2),
                field(3, "BLANK_CONDITION", "S01", 3)));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of(
                requiredRule(1L, null),
                requiredRule(2L, "DECISION_KIND = 'CAP_TREN'"),
                requiredRule(3L, "   ")));

        DocFormRenderDto out = service.renderForm("BBBGHSO", null, null);

        java.util.Map<String, Boolean> required = out.getFields().stream().collect(
                java.util.stream.Collectors.toMap(f -> f.getFieldKey(), f -> f.getIsRequired()));
        assertEquals(true, required.get("ALWAYS"));
        assertEquals(false, required.get("ONLY_WHEN_KIND"),
                "REQUIRED có APPLY_WHEN để FE xét theo giá trị form, BE không được đánh dấu bắt buộc vô điều kiện");
        assertEquals(true, required.get("BLANK_CONDITION"), "APPLY_WHEN toàn khoảng trắng = không điều kiện");
        assertEquals(1, out.getRules().stream().filter(r -> "ONLY_WHEN_KIND".equals(r.getFieldKey())).count(),
                "luật có điều kiện vẫn được trả trong rules cho FE");
    }

    @Test
    void gridColumnWithConditionalRequiredRuleStillShowsRequiredBecauseGridIgnoresApplyWhen() {
        when(sectionRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of());
        when(fieldRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeField.builder().docTypeFieldId(5L).docTypeId(DOC_TYPE_ID).fieldKey("QTY").gridKey("G1")
                        .sortOrder(1).colSpan(1).widget("INPUT").status(1).build()));
        when(gridRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeGrid.builder().docTypeGridId(9L).docTypeId(DOC_TYPE_ID).gridKey("G1").status(1).build()));
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of(
                requiredRule(5L, "DECISION_KIND = 'CAP_TREN'")));

        DocFormRenderDto out = service.renderForm("BBBGHSO", null, null);

        assertEquals(true, out.getGrids().get(0).getCols().get(0).getIsRequired(),
                "validate bỏ qua APPLY_WHEN của cột lưới (luôn áp) nên cột vẫn phải hiện *");
    }

    private static com.fis.configengine.entity.DocFieldRule requiredRule(long fieldId, String applyWhen) {
        return com.fis.configengine.entity.DocFieldRule.builder().docTypeFieldId(fieldId).ruleKind("REQUIRED")
                .applyWhen(applyWhen).status(1).build();
    }

    private static DocTypeLookup lookup(long id, String triggerField, int status) {
        return DocTypeLookup.builder().docTypeLookupId(id).docTypeId(DOC_TYPE_ID).triggerField(triggerField)
                .endpointCode("SECRET_ENDPOINT").onEditMode("REFETCH").fillMode("OVERWRITE").status(status).build();
    }

    private static DocTypeLookupMap lookupMap(long lookupId, String jsonPath, String fieldKey, int sort, int status) {
        return DocTypeLookupMap.builder().docTypeLookupId(lookupId).jsonPath(jsonPath).fieldKey(fieldKey)
                .sortOrder(sort).status(status).build();
    }
}
