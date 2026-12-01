package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeSectionDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Chuẩn hoá khối của lưới trước khi kiểm/ghi — payload kiểu cũ (khối KIND=GRID) và mã lệch hoa/thường (29/10). */
class DocTypeGridSyncLegacySectionTest {

    @Test
    void gridSectionOfOldPayload_movesToGridAndBecomesFieldsSection() {
        DocTypeSectionDto legacy = DocTypeSectionDto.builder().sectionCode("GOODS_SEC").kind("GRID").gridKey("goods").build();
        DocTypeGridDto grid = DocTypeGridDto.builder().gridKey("GOODS").build();

        DocTypeGridSync.normalizeGridSections(List.of(legacy), List.of(grid));

        assertThat(grid.getSectionCode()).isEqualTo("GOODS_SEC");
        assertThat(grid.getSortOrder()).as("NULL = cuối khối").isNull();
        assertThat(legacy.getKind()).isEqualTo("FIELDS");
        assertThat(legacy.getGridKey()).isNull();
    }

    @Test
    void gridAlreadyInSection_keepsItsSection() {
        DocTypeSectionDto legacy = DocTypeSectionDto.builder().sectionCode("OLD").kind("GRID").gridKey("GOODS").build();
        DocTypeSectionDto quality = DocTypeSectionDto.builder().sectionCode("QUALITY").kind("FIELDS").build();
        DocTypeGridDto grid = DocTypeGridDto.builder().gridKey("GOODS").sectionCode("QUALITY").sortOrder(5).build();

        DocTypeGridSync.normalizeGridSections(List.of(legacy, quality), List.of(grid));

        assertThat(grid.getSectionCode()).isEqualTo("QUALITY");
        assertThat(grid.getSortOrder()).isEqualTo(5);
    }

    @Test
    void sectionsWithoutGrids_keepLegacyGridSectionUntouched() {
        // Không gửi lưới = giữ lưới trên DB; xoá dấu GRID lúc này là cắt mối nối của lưới chưa có SECTION_CODE
        DocTypeSectionDto legacy = DocTypeSectionDto.builder().sectionCode("S").kind("GRID").gridKey("GOODS").build();

        DocTypeGridSync.normalizeGridSections(List.of(legacy), null);

        assertThat(legacy.getKind()).isEqualTo("GRID");
        assertThat(legacy.getGridKey()).isEqualTo("GOODS");
    }

    @Test
    void omittedSections_leaveGridsAlone() {
        DocTypeGridDto grid = DocTypeGridDto.builder().gridKey("GOODS").sectionCode("quality").build();

        DocTypeGridSync.normalizeGridSections(null, List.of(grid));

        assertThat(grid.getSectionCode()).isEqualTo("quality");
    }

    @Test
    void sectionCodeAndGroupBy_takeExactCaseOfSectionAndColumn() {
        DocTypeSectionDto quality = DocTypeSectionDto.builder().sectionCode("QUALITY").kind("FIELDS").build();
        DocTypeGridDto grid = DocTypeGridDto.builder().gridKey("CRITERIA").sectionCode(" quality ")
                .cols(List.of("CRITERIA_GROUP", "CRITERIA_NAME")).groupByField("criteria_group").build();

        DocTypeGridSync.normalizeGridSections(List.of(quality), List.of(grid));

        assertThat(grid.getSectionCode()).isEqualTo("QUALITY");
        assertThat(grid.getGroupByField()).isEqualTo("CRITERIA_GROUP");
    }
}
