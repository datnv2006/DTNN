package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.approval.DocApprovalEngineAdapter;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * Biến Flowable lúc start instance — BPMN NHAP_LTM_DTHAU rẽ KTCL trước/sau theo {@code inspectionKind}.
 * Từ 2026-10-08 biến này do {@link DocApprovalEngineAdapter#processVariables} dựng (engine dùng chung).
 */
class DocHeaderProcessVariablesTest {

    private final DocApprovalEngineAdapter adapter = new DocApprovalEngineAdapter(null, null, null, null, null, null, null, null, null);

    @Test
    void mangLoaiKiemTraVaoBienQuyTrinh() {
        DocHeader entity = new DocHeader();
        entity.setDocHeaderId(5L);
        entity.setDocTypeCode("BBLM");
        entity.setInspectionKind("1");

        Map<String, Object> vars = adapter.processVariables(entity);

        assertEquals("BBLM", vars.get("docTypeCode"));
        assertEquals("1", vars.get("inspectionKind"));
    }

    @Test
    void chuaCoLoaiKiemTra_vanCoKhoaGiaTriNull() {
        // Gateway BPMN đọc bằng execution.getVariable('inspectionKind') == null ⇒ khoá phải có mặt, giá trị null.
        DocHeader entity = new DocHeader();
        entity.setDocTypeCode("BBLM");

        Map<String, Object> vars = adapter.processVariables(entity);

        assertTrue(vars.containsKey("inspectionKind"));
        assertEquals(null, vars.get("inspectionKind"));
    }
}
