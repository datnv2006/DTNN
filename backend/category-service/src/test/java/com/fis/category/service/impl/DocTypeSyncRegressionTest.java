package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeFieldDto;
import com.fis.category.dto.DocTypeFieldParamDto;
import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeGridParamDto;
import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocTypeField;
import com.fis.category.entity.DocTypeFieldParam;
import com.fis.category.entity.DocTypeGrid;
import com.fis.category.entity.DocTypeGridParam;
import com.fis.category.entity.DocTypeListCol;
import com.fis.category.model.mapper.DocTypeFieldMapper;
import com.fis.category.model.mapper.DocTypeFieldParamMapper;
import com.fis.category.model.mapper.DocTypeGridMapper;
import com.fis.category.model.mapper.DocTypeListColMapper;
import com.fis.category.repository.DocFieldKeyRepository;
import com.fis.category.repository.DocTypeFieldParamRepository;
import com.fis.category.repository.DocTypeFieldRepository;
import com.fis.category.repository.DocTypeGridParamRepository;
import com.fis.category.repository.DocTypeGridRepository;
import com.fis.category.repository.DocTypeListColRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocTypeSyncRegressionTest {
    @Test
    void sourceKindOverrideMustSupplyItsOwnReferenceAndIsPersistedWhenComplete() {
        var fixture = new FieldSyncFixture();
        var field = DocTypeFieldDto.builder().fieldKey("QTY").sourceKind("SQL").build();
        var fields = List.of(field);
        List<DocTypeGridDto> noGrids = List.of();
        Map<String, String> noSections = Map.of();
        assertThatThrownBy(() -> fixture.sync.replace(7L, fields, noGrids, noSections))
                .isInstanceOf(ValidationException.class);
        field.setSourceRef("SELECT 1 FROM DUAL");
        fixture.sync.replace(7L, List.of(field), List.of(), Map.of());
        assertThat(fixture.storedFields.getFirst().getSourceKind()).isEqualTo("SQL");
        assertThat(fixture.storedFields.getFirst().getSourceRef()).isEqualTo("SELECT 1 FROM DUAL");
    }

    @Test
    void copyUsesSourceColumnMetadataAndParamsRatherThanTargetOrDictionaryDefaults() {
        var fixture = new FieldSyncFixture();
        fixture.storedFields.add(DocTypeField.builder().docTypeFieldId(9L).docTypeId(7L)
                .gridKey("GOODS").fieldKey("QTY").label("Nhãn đích cũ").widget("NUMBER").build());
        var source = DocTypeField.builder().docTypeFieldId(4L).docTypeId(2L).gridKey("GOODS")
                .fieldKey("QTY").label("Số lượng nguồn").widget("SELECT").colSpan(2)
                .sourceKind("SQL").sourceRef("SELECT 1 FROM DUAL").placeholder("Chọn lượng")
                .clearOnParentChange(0).clearOnClone(1).dependsOn("PARENT_ID")
                .visibleWhen("METHOD='IN'").readonlyWhen("FORM_MODE='VIEW'").defaultExpr("0").leadRowFrom("PARENT_ID").status(1).build();
        var snapshot = new DocTypeFieldSync.FieldsWithParams(List.of(source), Map.of(4L, List.of(
                DocTypeFieldParamDto.builder().paramName("parentId").fromFieldKey("PARENT_ID").build(),
                DocTypeFieldParamDto.builder().paramName("status").fixedValue("ACTIVE").build())));
        fixture.sync.replace(7L, List.of(DocTypeFieldDto.builder().fieldKey("PARENT_ID").build()),
                List.of(DocTypeGridDto.builder().gridKey("GOODS").cols(List.of("QTY")).build()),
                Map.of("GOODS", "DETAIL"), snapshot);
        var saved = fixture.storedFields.get(1);
        assertThat(saved).usingRecursiveComparison().ignoringFields("docTypeFieldId", "docTypeId", "sectionCode",
                "sortOrder", "createdBy", "createdAt", "updatedBy", "updatedAt").isEqualTo(source);
        assertThat(saved.getSectionCode()).isEqualTo("DETAIL");
        assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getParamName).containsExactly("parentId", "status");
        assertThat(fixture.storedParams).allMatch(p -> p.getDocTypeFieldId().equals(saved.getDocTypeFieldId()));
        // Source object and source parameter identities are never rewritten to the destination IDs.
        assertThat(source.getDocTypeId()).isEqualTo(2L);
        assertThat(snapshot.paramsByFieldId()).containsKey(4L);
    }

    @Test
    void parameterWithBothSourcesIsRejectedForFieldsAndGrids() {
        var fixture = new FieldSyncFixture();
        var header = DocTypeFieldDto.builder().fieldKey("QTY").sourceKind("API")
                .params(List.of(DocTypeFieldParamDto.builder().paramName("parentId")
                        .fromFieldKey("QTY").fixedValue("ACTIVE").build())).build();
        var headers = List.of(header);
        List<DocTypeGridDto> noGrids = List.of();
        Map<String, String> noSections = Map.of();
        assertThatThrownBy(() -> fixture.sync.replace(7L, headers, noGrids, noSections))
                .isInstanceOf(ValidationException.class);
        var grids = mock(DocTypeGridRepository.class);
        when(grids.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
        var sync = new DocTypeGridSync(grids, mock(DocTypeGridParamRepository.class),
                mock(DocTypeGridMapper.class), mock(MessageHelper.class));
        var grid = DocTypeGridDto.builder().gridKey("GOODS").params(List.of(DocTypeGridParamDto.builder()
                .paramName("parentId").fromFieldKey("QTY").fixedValue("ACTIVE").build())).build();
        var gridList = List.of(grid);
        assertThatThrownBy(() -> sync.replace(7L, gridList)).isInstanceOf(ValidationException.class);
    }

    @Test
    void savingHeaderEditTwicePreservesGridColumnConfigurationAndParamsByCompositeKey() {
        var fixture = new FieldSyncFixture();
        var goods = DocTypeField.builder().docTypeFieldId(11L).docTypeId(7L)
                .gridKey("GOODS").fieldKey("QTY").sectionCode("OLD").sortOrder(9)
                .label("Số lượng xuất").placeholder("Chọn số lượng").widget("SELECT").colSpan(0)
                .sourceKind("SQL").sourceRef("SELECT QTY FROM STOCK WHERE ID = :parentId")
                .dependsOn(" PARENT_ID, PROCESS_INSTANCE_ID ").clearOnParentChange(0)
                .visibleWhen("METHOD = 'XUAT'").readonlyWhen("FORM_MODE = 'EDIT'")
                .defaultExpr("0").leadRowFrom("PARENT_ID").status(0).build();
        var other = DocTypeField.builder().docTypeFieldId(12L).docTypeId(7L)
                .gridKey("OTHER").fieldKey("QTY").sortOrder(5)
                .label("Số lượng khác").widget("NUMBER").colSpan(null)
                .clearOnParentChange(1).status(null).build();
        var removed = DocTypeField.builder().docTypeFieldId(13L).docTypeId(7L)
                .gridKey("GOODS").fieldKey("REMOVED").label("Bỏ cột này").build();
        fixture.storedFields.addAll(List.of(goods, other, removed));
        fixture.storedParams.addAll(List.of(
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("parentId")
                        .fromFieldKey("PARENT_ID").sortOrder(1).build(),
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("direction")
                        .fixedValue("OUT").sortOrder(2).build(),
                DocTypeFieldParam.builder().docTypeFieldId(12L).paramName("other")
                        .fixedValue("0").sortOrder(1).build(),
                DocTypeFieldParam.builder().docTypeFieldId(13L).paramName("removed")
                        .fixedValue("gone").sortOrder(1).build()));
        var header = DocTypeFieldDto.builder().fieldKey("PARENT_ID").label("Nhãn đầu form mới").build();
        var grids = List.of(
                DocTypeGridDto.builder().gridKey(" GOODS ").cols(List.of("QTY", "NEW_NUMBER")).build(),
                DocTypeGridDto.builder().gridKey("OTHER").cols(List.of("QTY")).build());

        for (int save = 0; save < 2; save++) {
            Map<String, Long> ids = fixture.sync.replace(7L, List.of(header), grids, Map.of("GOODS", "DETAIL"));

            assertThat(fixture.storedFields).extracting(DocTypeField::getFieldKey)
                    .containsExactly("PARENT_ID", "QTY", "NEW_NUMBER", "QTY");
            assertThat(fixture.storedFields.getFirst().getLabel()).isEqualTo("Nhãn đầu form mới");
            var savedGoods = fixture.storedFields.get(1);
            var savedOther = fixture.storedFields.get(3);
            for (var pair : List.of(List.of(savedGoods, goods), List.of(savedOther, other))) {
                assertThat(pair.getFirst()).usingRecursiveComparison()
                        .ignoringFields("docTypeFieldId", "sectionCode", "sortOrder",
                                "createdBy", "createdAt", "updatedBy", "updatedAt")
                        .isEqualTo(pair.get(1));
            }
            assertThat(savedGoods.getSectionCode()).isEqualTo("DETAIL");
            assertThat(savedGoods.getSortOrder()).isEqualTo(1);
            assertThat(fixture.storedFields.get(2).getWidget()).isEqualTo("NUMBER");
            assertThat(fixture.storedFields.get(2).getLabel()).isNull();
            assertThat(fixture.storedFields.get(2).getColSpan()).isEqualTo(1);
            assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getParamName)
                    .containsExactly("parentId", "direction", "other");
            assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getDocTypeFieldId)
                    .containsExactly(ids.get("GOODS::QTY"), ids.get("GOODS::QTY"), ids.get("OTHER::QTY"));
            assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getSortOrder).containsExactly(1, 2, 1);
            assertThat(fixture.storedParams.getFirst().getFromFieldKey()).isEqualTo("PARENT_ID");
            assertThat(fixture.storedParams.get(1).getFixedValue()).isEqualTo("OUT");
            assertThat(fixture.storedParams.get(2).getFixedValue()).isEqualTo("0");
        }
    }

    @Test
    void removedParentsArePrunedWhileRemainingGridParentsContextAndFixedParamsAreKept() {
        var fixture = new FieldSyncFixture();
        fixture.storedFields.addAll(List.of(
                DocTypeField.builder().docTypeFieldId(11L).docTypeId(7L).gridKey("GOODS").fieldKey("QTY")
                        .label("Giữ nhãn").widget("SELECT").sourceKind("SQL")
                        .dependsOn("REMOVED_HEADER, GOODS_ID, REMOVED_COL, PROCESS_INSTANCE_ID")
                        .clearOnParentChange(0).status(1).build(),
                DocTypeField.builder().docTypeFieldId(12L).docTypeId(7L).gridKey("GOODS").fieldKey("TOTAL")
                        .widget("NUMBER").dependsOn("REMOVED_HEADER,REMOVED_COL").build(),
                DocTypeField.builder().docTypeFieldId(14L).docTypeId(7L)
                        .fieldKey("REMOVED_HEADER").widget("INPUT").build(),
                DocTypeField.builder().docTypeFieldId(15L).docTypeId(7L).gridKey("GOODS")
                        .fieldKey("REMOVED_COL").widget("INPUT").build()));
        fixture.storedParams.addAll(List.of(
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("oldHeader")
                        .fromFieldKey("REMOVED_HEADER").sortOrder(1).build(),
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("goodsId")
                        .fromFieldKey("GOODS_ID").sortOrder(2).build(),
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("oldColumn")
                        .fromFieldKey("REMOVED_COL").sortOrder(3).build(),
                DocTypeFieldParam.builder().docTypeFieldId(11L).paramName("fixed")
                        .fixedValue("0").sortOrder(4).build()));

        fixture.sync.replace(7L, List.of(), List.of(DocTypeGridDto.builder().gridKey("GOODS")
                .cols(List.of("QTY", "GOODS_ID", "TOTAL")).build()), Map.of());

        assertThat(fixture.storedFields.getFirst().getDependsOn()).isEqualTo("GOODS_ID,PROCESS_INSTANCE_ID");
        assertThat(fixture.storedFields.getFirst().getLabel()).isEqualTo("Giữ nhãn");
        assertThat(fixture.storedFields.get(2).getDependsOn()).isNull();
        assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getParamName).containsExactly("goodsId", "fixed");
        assertThat(fixture.storedParams).extracting(DocTypeFieldParam::getSortOrder).containsExactly(1, 2);
        assertThat(fixture.storedParams.getFirst().getFromFieldKey()).isEqualTo("GOODS_ID");
        assertThat(fixture.storedParams.get(1).getFixedValue()).isEqualTo("0");
    }

    @Test
    void leadRowFromIsKeptWhenClientOmitsMapAndWrittenExactlyWhenMapIsSent() {
        var fixture = new FieldSyncFixture();
        fixture.storedFields.addAll(List.of(
                DocTypeField.builder().docTypeFieldId(21L).docTypeId(7L).gridKey("LINES").fieldKey("NAME")
                        .widget("INPUT").leadRowFrom("GOODS_NAME").status(1).build(),
                DocTypeField.builder().docTypeFieldId(22L).docTypeId(7L).gridKey("LINES").fieldKey("UOM")
                        .widget("INPUT").leadRowFrom("UOM").status(1).build()));
        var header = List.of(DocTypeFieldDto.builder().fieldKey("GOODS_NAME").build());

        // Client cũ / tệp cấu hình cũ: không gửi map ⇒ giữ nguyên giá trị đang lưu (trước 30/10 lưu lại là mất).
        fixture.sync.replace(7L, header, List.of(DocTypeGridDto.builder().gridKey("LINES")
                .cols(List.of("NAME", "UOM")).build()), Map.of());
        assertThat(fixture.storedFields).extracting(DocTypeField::getLeadRowFrom)
                .containsExactly(null, "GOODS_NAME", "UOM");
        assertThat(fixture.sync.loadGridColLeadRowFrom(fixture.storedFields))
                .isEqualTo(Map.of("LINES", Map.of("NAME", "GOODS_NAME", "UOM", "UOM")));

        // Màn cấu hình gửi map ⇒ ghi đúng theo map; cột vắng mặt hoặc giá trị trống ⇒ để trống.
        fixture.sync.replace(7L, header, List.of(DocTypeGridDto.builder().gridKey("LINES")
                .cols(List.of("NAME", "UOM")).colLeadRowFrom(Map.of("name", " GOODS_NAME_2 ")).build()), Map.of());
        assertThat(fixture.storedFields).extracting(DocTypeField::getLeadRowFrom)
                .containsExactly(null, "GOODS_NAME_2", null);
        assertThat(fixture.sync.loadGridColLeadRowFrom(fixture.storedFields))
                .isEqualTo(Map.of("LINES", Map.of("NAME", "GOODS_NAME_2")));
    }

    @Test
    void movingColumnToAnotherGridUsesNewColumnDefaults() {
        var fixture = new FieldSyncFixture();
        fixture.storedFields.add(DocTypeField.builder().docTypeFieldId(11L).docTypeId(7L)
                .gridKey("OLD_GRID").fieldKey("QTY").label("Nhãn lưới cũ").widget("SELECT").build());
        fixture.storedParams.add(DocTypeFieldParam.builder().docTypeFieldId(11L)
                .paramName("old").fixedValue("1").build());

        fixture.sync.replace(7L, List.of(), List.of(DocTypeGridDto.builder()
                .gridKey("NEW_GRID").cols(List.of("QTY")).build()), Map.of());

        assertThat(fixture.storedFields.getFirst().getLabel()).isNull();
        assertThat(fixture.storedFields.getFirst().getWidget()).isEqualTo("NUMBER");
        assertThat(fixture.storedParams).isEmpty();
    }

    private static final class FieldSyncFixture {
        private final List<DocTypeField> storedFields = new ArrayList<>();
        private final List<DocTypeFieldParam> storedParams = new ArrayList<>();
        private final DocTypeFieldSync sync;

        private FieldSyncFixture() {
            var fields = mock(DocTypeFieldRepository.class);
            var params = mock(DocTypeFieldParamRepository.class);
            var dictionary = mock(DocFieldKeyRepository.class);
            sync = new DocTypeFieldSync(fields, params, mock(DocTypeFieldMapper.class),
                    mock(DocTypeFieldParamMapper.class), dictionary, mock(MessageHelper.class));
            when(fields.findByDocTypeIdOrderByGridKeyAscSortOrderAsc(7L))
                    .thenAnswer(call -> new ArrayList<>(storedFields));
            when(params.findByDocTypeFieldIdInOrderByDocTypeFieldIdAscSortOrderAsc(anyList())).thenAnswer(call -> {
                List<Long> ids = call.getArgument(0);
                return storedParams.stream().filter(p -> ids.contains(p.getDocTypeFieldId())).toList();
            });
            doAnswer(call -> {
                List<Long> ids = call.getArgument(0);
                storedParams.removeIf(p -> ids.contains(p.getDocTypeFieldId()));
                return null;
            }).when(params).deleteByDocTypeFieldIdIn(anyList());
            doAnswer(call -> { storedFields.clear(); return null; }).when(fields).deleteByDocTypeId(7L);
            var nextId = new AtomicLong(100L);
            when(fields.saveAll(anyList())).thenAnswer(call -> {
                List<DocTypeField> rows = call.getArgument(0);
                rows.forEach(row -> row.setDocTypeFieldId(nextId.getAndIncrement()));
                storedFields.addAll(rows);
                return rows;
            });
            when(params.saveAll(anyList())).thenAnswer(call -> {
                List<DocTypeFieldParam> rows = call.getArgument(0);
                storedParams.addAll(rows);
                return rows;
            });
            when(dictionary.findByFieldKey(anyString())).thenAnswer(call -> Optional.of(DocFieldKey.builder()
                    .fieldKey(call.getArgument(0)).dataType("NUMBER").sourceKind("API").status(1).build()));
        }
    }

    @Test
    void fieldReplacementKeepsHeaderAndGridOrderAndBindsParamsToSavedIds() {
        var fields = mock(DocTypeFieldRepository.class);
        var params = mock(DocTypeFieldParamRepository.class);
        var dictionary = mock(DocFieldKeyRepository.class);
        var sync = new DocTypeFieldSync(fields, params, mock(DocTypeFieldMapper.class),
                mock(DocTypeFieldParamMapper.class), dictionary, mock(MessageHelper.class));
        var headerKey = DocFieldKey.builder().fieldKey("PARENT_ID").dataType("NUMBER").sourceKind("API").status(1).build();
        var gridKey = DocFieldKey.builder().fieldKey("QTY").dataType("NUMBER").status(1).build();
        when(dictionary.findByFieldKey("PARENT_ID")).thenReturn(Optional.of(headerKey));
        when(dictionary.findByFieldKey("QTY")).thenReturn(Optional.of(gridKey));
        List<DocTypeField> saved = new ArrayList<>();
        when(fields.saveAll(anyList())).thenAnswer(call -> {
            List<DocTypeField> rows = call.getArgument(0);
            for (int i = 0; i < rows.size(); i++) rows.get(i).setDocTypeFieldId(100L + i);
            saved.addAll(rows);
            return rows;
        });
        var header = DocTypeFieldDto.builder().fieldKey(" PARENT_ID ").status(0).colSpan(0)
                .clearOnParentChange(0).params(Arrays.asList(null, DocTypeFieldParamDto.builder()
                        .paramName("parentId").fixedValue("0").build())).build();
        var grid = DocTypeGridDto.builder().gridKey(" GOODS ").cols(List.of("", "QTY")).build();

        Map<String, Long> result = sync.replace(7L, Arrays.asList(null, header), List.of(grid), Map.of("GOODS", "DETAIL"));

        assertThat(result).containsEntry("PARENT_ID", 100L).containsEntry("GOODS::QTY", 101L);
        assertThat(saved).extracting(DocTypeField::getSortOrder).containsExactly(1, 1);
        assertThat(saved.getFirst().getStatus()).isZero();
        assertThat(saved.getFirst().getColSpan()).isZero();
        assertThat(saved.getFirst().getClearOnParentChange()).isZero();
        assertThat(saved.getFirst().getWidget()).isEqualTo("NUMBER");
        assertThat(saved.get(1).getSectionCode()).isEqualTo("DETAIL");
        assertThat(saved.get(1).getWidget()).isEqualTo("NUMBER");
        ArgumentCaptor<Iterable<DocTypeFieldParam>> captured = ArgumentCaptor.captor();
        verify(params).saveAll(captured.capture());
        var parameter = captured.getValue().iterator().next();
        assertThat(parameter.getDocTypeFieldId()).isEqualTo(100L);
        assertThat(parameter.getFixedValue()).isEqualTo("0");
        assertThat(parameter.getSortOrder()).isEqualTo(1);
        var ordered = inOrder(fields);
        ordered.verify(fields).deleteByDocTypeId(7L);
        ordered.verify(fields).flush();
        ordered.verify(fields).saveAll(anyList());
    }

    @Test
    void omittedFieldsKeepExistingButEmptyListsDelete() {
        var fields = mock(DocTypeFieldRepository.class);
        var params = mock(DocTypeFieldParamRepository.class);
        var dictionary = mock(DocFieldKeyRepository.class);
        var sync = new DocTypeFieldSync(fields, params, mock(DocTypeFieldMapper.class),
                mock(DocTypeFieldParamMapper.class), dictionary, mock(MessageHelper.class));
        sync.replace(7L, null, null, null);
        verifyNoInteractions(params, dictionary);
        sync.replace(7L, List.of(), List.of(), null);
        verify(fields).deleteByDocTypeId(7L);
        verify(fields).flush();
    }

    @Test
    void gridReplacementPreservesZerosDefaultsAndParameterOrder() {
        var grids = mock(DocTypeGridRepository.class);
        var params = mock(DocTypeGridParamRepository.class);
        var sync = new DocTypeGridSync(grids, params, mock(DocTypeGridMapper.class), mock(MessageHelper.class));
        when(grids.saveAll(anyList())).thenAnswer(call -> {
            List<DocTypeGrid> rows = call.getArgument(0);
            rows.getFirst().setDocTypeGridId(90L);
            return rows;
        });
        var grid = DocTypeGridDto.builder().gridKey(" GOODS ").allowAddRow(0).status(0)
                .params(Arrays.asList(null, DocTypeGridParamDto.builder().paramName("warehouseId").fixedValue("0").build())).build();
        List<DocTypeGrid> saved = sync.replace(7L, List.of(grid));
        assertThat(saved.getFirst().getGridKey()).isEqualTo("GOODS");
        assertThat(saved.getFirst().getAllowAddRow()).isZero();
        assertThat(saved.getFirst().getAllowDelRow()).isEqualTo(1);
        assertThat(saved.getFirst().getSourceKind()).isEqualTo("MANUAL");
        assertThat(saved.getFirst().getStatus()).isZero();
        ArgumentCaptor<Iterable<DocTypeGridParam>> captured = ArgumentCaptor.captor();
        verify(params).saveAll(captured.capture());
        var parameter = captured.getValue().iterator().next();
        assertThat(parameter.getDocTypeGridId()).isEqualTo(90L);
        assertThat(parameter.getFixedValue()).isEqualTo("0");
        assertThat(parameter.getSortOrder()).isEqualTo(1);
    }

    @Test
    void gridParameterWithoutSourceIsStillRejected() {
        var grids = mock(DocTypeGridRepository.class);
        var sync = new DocTypeGridSync(grids, mock(DocTypeGridParamRepository.class),
                mock(DocTypeGridMapper.class), mock(MessageHelper.class));
        when(grids.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
        var grid = DocTypeGridDto.builder().gridKey("GOODS").params(List.of(
                DocTypeGridParamDto.builder().paramName("warehouseId").build())).build();
        List<DocTypeGridDto> input = List.of(grid);
        assertThatThrownBy(() -> sync.replace(7L, input)).isInstanceOf(ValidationException.class);
    }

    @Test
    void listColumnKeepsExplicitZerosAndDictionaryDefaults() {
        var columns = mock(DocTypeListColRepository.class);
        var dictionary = mock(DocFieldKeyRepository.class);
        var sync = new DocTypeListColSync(columns, mock(DocTypeListColMapper.class), dictionary, mock(MessageHelper.class));
        when(dictionary.findByFieldKey("DOC_NO")).thenReturn(Optional.of(DocFieldKey.builder()
                .fieldKey("DOC_NO").labelVi("Số chứng từ").clickAction("DOC_DETAIL").build()));
        var column = DocTypeListColDto.builder().fieldKey("DOC_NO").isSortable(0).isDefault(0).status(0).build();
        sync.replace(7L, List.of(column));
        ArgumentCaptor<Iterable<DocTypeListCol>> captured = ArgumentCaptor.captor();
        verify(columns).saveAll(captured.capture());
        var saved = captured.getValue().iterator().next();
        assertThat(saved.getLabel()).isEqualTo("Số chứng từ");
        assertThat(saved.getClickAction()).isEqualTo("DOC_DETAIL");
        assertThat(saved.getIsSortable()).isZero();
        assertThat(saved.getIsDefault()).isZero();
        assertThat(saved.getStatus()).isZero();
        assertThat(saved.getWidthPx()).isEqualTo(150);
        assertThat(saved.getSortOrder()).isEqualTo(1);
    }

    /** Lưu lại không sửa gì: cột ĐÃ CÓ giữ đúng giá trị đang lưu kể cả NULL; cột MỚI mới nhận mặc định Từ điển trường. */
    @Test
    void listColumnResaveKeepsStoredNullsAndOnlyNewColumnsGetDictionaryDefaults() {
        var columns = mock(DocTypeListColRepository.class);
        var dictionary = mock(DocFieldKeyRepository.class);
        var sync = new DocTypeListColSync(columns, mock(DocTypeListColMapper.class), dictionary, mock(MessageHelper.class));
        when(dictionary.findByFieldKey("ORDER_NO")).thenReturn(Optional.of(DocFieldKey.builder()
                .fieldKey("ORDER_NO").labelVi("Số lệnh").clickAction("REF_DOC").clickTarget("ORDER").build()));
        when(dictionary.findByFieldKey("VOUCHER_NO")).thenReturn(Optional.of(DocFieldKey.builder()
                .fieldKey("VOUCHER_NO").labelVi("Số phiếu").clickAction("REF_DOC").clickTarget("VOUCHER").build()));
        when(columns.findByDocTypeIdOrderBySortOrderAsc(7L)).thenReturn(List.of(DocTypeListCol.builder()
                .fieldKey("ORDER_NO").label("Số lệnh nhập").isSortable(0).isDefault(1).inQuickSearch(1).inAdvFilter(0)
                .status(1).build()));
        // Client gửi lại đúng như đã nạp (ô trống = null); thêm một cột mới chưa khai gì
        var kept = DocTypeListColDto.builder().fieldKey("ORDER_NO ").label("Số lệnh nhập").isSortable(0).isDefault(1)
                .inQuickSearch(1).inAdvFilter(0).status(1).build();
        var added = DocTypeListColDto.builder().fieldKey("VOUCHER_NO").build();
        sync.replace(7L, List.of(kept, added));

        ArgumentCaptor<Iterable<DocTypeListCol>> captured = ArgumentCaptor.captor();
        verify(columns).saveAll(captured.capture());
        var saved = new ArrayList<DocTypeListCol>();
        captured.getValue().forEach(saved::add);
        var orderNo = saved.get(0);
        assertThat(orderNo.getClickAction()).isNull();
        assertThat(orderNo.getClickTarget()).isNull();
        assertThat(orderNo.getWidthPx()).isNull();
        assertThat(orderNo.getLabel()).isEqualTo("Số lệnh nhập");
        assertThat(orderNo.getIsSortable()).isZero();
        assertThat(orderNo.getInQuickSearch()).isEqualTo(1);
        var voucherNo = saved.get(1);
        assertThat(voucherNo.getClickAction()).isEqualTo("REF_DOC");
        assertThat(voucherNo.getClickTarget()).isEqualTo("VOUCHER");
        assertThat(voucherNo.getLabel()).isEqualTo("Số phiếu");
        assertThat(voucherNo.getWidthPx()).isEqualTo(150);
        assertThat(saved).extracting(DocTypeListCol::getSortOrder).containsExactly(1, 2);
    }

    /** Cột đã có: người cấu hình đổi/xoá giá trị thì ghi đúng; cờ NOT NULL client bỏ trống thì giữ giá trị đang lưu. */
    @Test
    void listColumnResaveAppliesExplicitEditsAndKeepsStoredFlagsWhenOmitted() {
        var columns = mock(DocTypeListColRepository.class);
        var dictionary = mock(DocFieldKeyRepository.class);
        var sync = new DocTypeListColSync(columns, mock(DocTypeListColMapper.class), dictionary, mock(MessageHelper.class));
        when(dictionary.findByFieldKey("DOC_NO")).thenReturn(Optional.of(DocFieldKey.builder()
                .fieldKey("DOC_NO").labelVi("Số chứng từ").clickAction("DOC_DETAIL").build()));
        when(columns.findByDocTypeIdOrderBySortOrderAsc(7L)).thenReturn(List.of(DocTypeListCol.builder()
                .fieldKey("DOC_NO").label("Số").isSortable(0).isDefault(0).inQuickSearch(1).inAdvFilter(1)
                .widthPx(200).clickAction("DOC_DETAIL").status(0).build()));
        var edited = DocTypeListColDto.builder().fieldKey("DOC_NO").label(" ").clickAction("").widthPx(90).build();
        sync.replace(7L, List.of(edited));

        ArgumentCaptor<Iterable<DocTypeListCol>> captured = ArgumentCaptor.captor();
        verify(columns).saveAll(captured.capture());
        var saved = captured.getValue().iterator().next();
        assertThat(saved.getClickAction()).isNull();
        assertThat(saved.getLabel()).isNull();
        assertThat(saved.getWidthPx()).isEqualTo(90);
        assertThat(saved.getIsSortable()).isZero();
        assertThat(saved.getIsDefault()).isZero();
        assertThat(saved.getInQuickSearch()).isEqualTo(1);
        assertThat(saved.getInAdvFilter()).isEqualTo(1);
        assertThat(saved.getStatus()).isZero();
    }
}
