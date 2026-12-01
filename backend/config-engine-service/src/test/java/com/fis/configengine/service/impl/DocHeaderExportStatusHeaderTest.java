package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocTypeListCol;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tiêu đề cột Trạng thái của file Excel danh sách theo cột trạng thái khai ở DOC_TYPE_LIST_COL, không theo REQUIRE_APPROVAL
 * (30/10: QĐ xuất bật REQUIRE_APPROVAL=1 để gửi QLVB ký mà ô vẫn là Trạng thái thực hiện).
 */
class DocHeaderExportStatusHeaderTest {

    private static DocTypeListCol col(String key, int isDefault) {
        return DocTypeListCol.builder().fieldKey(key).isDefault(isDefault).build();
    }

    @Test
    void executionStatusColumnWinsOverRequireApproval() {
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(col("DOC_NO", 1), col("EXECUTION_STATUS", 1)), 1)).isTrue();
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(col("execution_status", 1)), 0)).isTrue();
    }

    @Test
    void approvalStatusColumnOrHiddenColumnFallsBackAsBefore() {
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(col("APPROVAL_STATUS", 1)), 0)).isFalse();
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(col("EXECUTION_STATUS", 0)), 1)).isFalse();
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(col("DOC_NO", 1)), 0)).isTrue();
        assertThat(DocHeaderExportService.executionStatusHeader(List.of(), 1)).isFalse();
    }
}
