package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * NHVK (nhap-hang-vao-kho.md §Kiểm tra khi lưu, §Trạng thái): serial không trùng toàn hệ thống theo kiểu đang chọn, bộ
 * phận thuộc thiết bị, số đã nhập + trạng thái ghi vào DOC_ATTR, phiếu nhập hủy ⇒ Hủy theo phiếu.
 */
class DocImportSerialRulesTest {
    private final TestExecConfig exec = TestExecConfig.seeded();

    private NamedParameterJdbcTemplate jdbc;
    private DocHeaderRepository headers;
    private DocAttrService attrService;
    private DocSerialProgress progress;
    private DocImportSerialRules rules;

    @BeforeEach
    void setUp() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        headers = mock(DocHeaderRepository.class);
        attrService = mock(DocAttrService.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0)
                + (i.getArguments().length > 1 ? ":" + i.getArgument(1) : ""));
        when(messages.getMessage(anyString())).thenAnswer(i -> i.getArgument(0));
        when(jdbc.queryForList(anyString(), anyMap())).thenReturn(List.of());
        when(headers.findByDirectionAndDocNoOrderByDocHeaderIdDesc(any(), any())).thenReturn(List.of());
        progress = new DocSerialProgress(mock(DocWorkflowSupport.class), exec, headers, messages);
        exec.set("serial-progress.doc-types", "NHVK");
        exec.set("serial-progress.expected-field", "ACTUAL_QTY");
        exec.set("serial-progress.grids", "SERIAL");
        exec.set("serial-progress.qty-columns", "LOT_QTY");
        ReflectionTestUtils.setField(progress, "docAttrService", attrService);
        rules = new DocImportSerialRules(progress, jdbc, messages);
    }

    private static Map<String, String> row(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    @Test
    void lotTypeCountsLotQuantitiesOnlyAndWritesProgress() {
        Map<String, List<Map<String, String>>> grids = Map.of(
                "SERIAL_LOT", List.of(row("SERIAL_NO", "LO-1", "LOT_QTY", "3"), row("SERIAL_NO", "LO-2", "LOT_QTY", "2")),
                "SERIAL", List.of(row("SERIAL_NO", "CU-1")));
        Map<String, String> attrs = Map.of("SERIAL_TYPE", "1", "ACTUAL_QTY", "5");

        Map<String, String> saved = rules.onSave("NHVK", 9L, "PNK-1", attrs, grids, Map.of("SERIAL_TYPE", "1"));

        assertThat(saved).containsEntry("SERIAL_ENTERED_QTY", "5").containsEntry("SERIAL_PROGRESS", "HoanThanh")
                .containsEntry("SERIAL_TYPE", "1");
        assertThat(progress.enteredQty(grids, "2")).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(progress.enteredQty(grids, null)).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void deviceTypeNotYetCompleteIsInProgressAndOtherDocTypesAreUntouched() {
        Map<String, List<Map<String, String>>> grids = Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"), row("SERIAL_NO", "")));
        Map<String, String> saved = rules.onSave("NHVK", null, "PNK-1", Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "2"),
                grids, Map.of());

        assertThat(saved).containsEntry("SERIAL_ENTERED_QTY", "1").containsEntry("SERIAL_PROGRESS", "DangNhap");
        Map<String, String> other = Map.of("X", "1");
        assertThat(rules.onSave("PNK", null, null, other, grids, other)).isSameAs(other);
    }

    @Test
    void duplicateAcrossDeviceAndPartGridsIsRejected() {
        Map<String, List<Map<String, String>>> grids = Map.of(
                "SERIAL", List.of(row("SERIAL_NO", "TB-1")),
                "SERIAL_PART", List.of(row("DEVICE_SERIAL_NO", "TB-1", "SERIAL_NO", "TB-1")));

        Map<String, String> attrs = Map.of("SERIAL_TYPE", "3");

        assertThatThrownBy(() -> rules.validate("NHVK", null, "PNK-1", attrs, grids))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.duplicateInList:TB-1");
    }

    @Test
    void partMustBelongToADeviceOfTheList() {
        Map<String, List<Map<String, String>>> grids = Map.of(
                "SERIAL", List.of(row("SERIAL_NO", "TB-1")),
                "SERIAL_PART", List.of(row("DEVICE_SERIAL_NO", "TB-9", "SERIAL_NO", "BP-1")));

        Map<String, String> deviceAttrs = Map.of("SERIAL_TYPE", "3");

        assertThatThrownBy(() -> rules.validate("NHVK", null, "PNK-1", deviceAttrs, grids))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.partWithoutDevice:1");
        // Kiểu 2 không xét lưới bộ phận
        assertThatCode(() -> rules.validate("NHVK", null, "PNK-1", Map.of("SERIAL_TYPE", "2"), grids))
                .doesNotThrowAnyException();
    }

    @Test
    void serialHeldByAnotherDocOfItsActiveGridIsRejectedNamingTheReceipt() {
        when(jdbc.queryForList(contains("FROM DOC_GRID_ATTR g"), anyMap())).thenReturn(List.of(
                Map.of("DOC_HEADER_ID", 7, "GRID_KEY", "SERIAL", "SERIAL_NO", "TB-1", "VOUCHER_NO", "PNK-7",
                        "SERIAL_TYPE", "2")));

        Map<String, String> attrs = Map.of("SERIAL_TYPE", "2");
        Map<String, List<Map<String, String>>> grids = Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1")));

        assertThatThrownBy(() -> rules.validate("NHVK", 9L, "PNK-1", attrs, grids))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.heldByVoucher:TB-1");
        // Phiếu Đã hủy / Từ chối giải phóng serial; phiếu Đã duyệt: serial kiểm ở tồn kho (vòng 8 Q27, vòng 9 Q9)
        verify(jdbc).queryForList(contains("APPROVAL_STATUS IN (:released)"),
                argThat((Map<String, ?> p) -> List.of(AppConstants.ApprovalStatus.CANCELLED,
                        AppConstants.ApprovalStatus.REJECTED, AppConstants.ApprovalStatus.APPROVED).equals(p.get("released"))
                        && Long.valueOf(9L).equals(p.get("self"))));
    }

    @Test
    void staleRowOfAnotherDocsInactiveGridDoesNotBlock() {
        // Chứng từ kia đã đổi sang kiểu 1: dòng còn lại ở lưới SERIAL không còn hiệu lực
        when(jdbc.queryForList(contains("FROM DOC_GRID_ATTR g"), anyMap())).thenReturn(List.of(
                Map.of("DOC_HEADER_ID", 7, "GRID_KEY", "SERIAL", "SERIAL_NO", "TB-1", "VOUCHER_NO", "PNK-7",
                        "SERIAL_TYPE", "1")));

        assertThatCode(() -> rules.validate("NHVK", 9L, "PNK-1", Map.of("SERIAL_TYPE", "2"),
                Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"))))).doesNotThrowAnyException();
    }

    @Test
    void serialAlreadyInStockFromAnotherReceiptIsRejected() {
        when(jdbc.queryForList(contains("STOCK_INVENTORY_DETAIL"), anyMap())).thenReturn(List.of(
                Map.of("SERIAL_NO", "LO-1", "IMPORT_VOUCHER_NO", "PNK-3")));

        Map<String, String> attrs = Map.of("SERIAL_TYPE", "1");
        Map<String, List<Map<String, String>>> grids = Map.of("SERIAL_LOT",
                List.of(row("SERIAL_NO", "LO-1", "LOT_QTY", "2")));

        assertThatThrownBy(() -> rules.validate("NHVK", 9L, "PNK-1", attrs, grids))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.heldByVoucher:LO-1");
    }

    @Test
    void cancelledReceiptMarksItsSerialDocsAndCancelledStatusWins() {
        DocHeader pnk = DocHeader.builder().docHeaderId(1L).docNo("PNK-1").direction("IMPORT")
                .approvalStatus(AppConstants.ApprovalStatus.CANCELLED).status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), any(), any()))
                .thenReturn(List.of(DocHeader.builder().docHeaderId(50L).build()));

        rules.onVoucherCancelled(pnk);

        verify(attrService).upsertAttrs(50L, Map.of("SERIAL_PROGRESS", "HuyTheoPhieu"));
        when(headers.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "PNK-1")).thenReturn(List.of(pnk));
        assertThat(rules.onSave("NHVK", 50L, "PNK-1", Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "1"),
                Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"))), Map.of()))
                .containsEntry("SERIAL_PROGRESS", "HuyTheoPhieu");
    }
    // ---- Vòng 8 Q17–Q18, vòng 9 Q10 ----

    @Test
    void serialsMayBeFewerButNotMoreThanTheReceivedQuantity() {
        Map<String, List<Map<String, String>>> three = Map.of("SERIAL",
                List.of(row("SERIAL_NO", "TB-1"), row("SERIAL_NO", "TB-2"), row("SERIAL_NO", "TB-3")));

        assertThatCode(() -> rules.validate("NHVK", null, "PNK-1", Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "5"), three))
                .doesNotThrowAnyException();
        Map<String, String> tooFewReceived = Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "2");
        assertThatThrownBy(() -> rules.validate("NHVK", null, "PNK-1", tooFewReceived, three)).isInstanceOf(ValidationException.class).hasMessage("stock.serial.overVoucher:3");
    }

    @Test
    void stockCheckIgnoresSerialsThatAlreadyLeft() {
        rules.validate("NHVK", 9L, "PNK-1", Map.of("SERIAL_TYPE", "2"), Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"))));

        verify(jdbc).queryForList(contains("d.QTY > 0"), anyMap());
    }

    @Test
    void approvedReceiptLocksItsSerialsWhenTheRuleIsOn() {
        when(jdbc.queryForList(contains("SELECT v.APPROVAL_STATUS"), anyMap(), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(List.of(AppConstants.ApprovalStatus.APPROVED));
        Map<String, List<Map<String, String>>> grids = Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1")));
        Map<String, String> attrs = Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "1");

        assertThatCode(() -> rules.onSave("NHVK", 9L, "PNK-1", attrs, grids, attrs)).doesNotThrowAnyException();

        DocBranchKinds kinds = mock(DocBranchKinds.class);
        when(kinds.on(DocBranchKinds.Rule.SERIAL_LOCK_AFTER_VOUCHER_APPROVED)).thenReturn(true);
        ReflectionTestUtils.setField(rules, "branchKinds", kinds);
        assertThatThrownBy(() -> rules.onSave("NHVK", 9L, "PNK-1", attrs, grids, attrs))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.voucherApproved:PNK-1");
        // Phiếu còn Dự thảo / Chờ duyệt: nhập được
        when(jdbc.queryForList(contains("SELECT v.APPROVAL_STATUS"), anyMap(), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(List.of("ChoDuyet"));
        assertThatCode(() -> rules.onSave("NHVK", 9L, "PNK-1", attrs, grids, attrs)).doesNotThrowAnyException();
    }

    @Test
    void lockedByVoucherOnlyForSerialDocsOfAnApprovedReceiptWhenTheRuleIsOn() {
        when(jdbc.queryForList(contains("SELECT v.APPROVAL_STATUS"), anyMap(), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(List.of(AppConstants.ApprovalStatus.APPROVED));
        assertThat(rules.lockedByVoucher("NHVK", "PNK-1")).isFalse();

        DocBranchKinds kinds = mock(DocBranchKinds.class);
        when(kinds.on(DocBranchKinds.Rule.SERIAL_LOCK_AFTER_VOUCHER_APPROVED)).thenReturn(true);
        ReflectionTestUtils.setField(rules, "branchKinds", kinds);
        assertThat(rules.lockedByVoucher("NHVK", "PNK-1")).isTrue();
        assertThat(rules.lockedByVoucher("PNK", "PNK-1")).isFalse();
        assertThat(rules.lockedByVoucher("NHVK", null)).isFalse();
        when(jdbc.queryForList(contains("SELECT v.APPROVAL_STATUS"), anyMap(), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(List.of("ChoDuyet"));
        assertThat(rules.lockedByVoucher("NHVK", "PNK-1")).isFalse();
    }

    @Test
    void receiptQuantityChangeClearsItsSerialsAndDeletionRemovesTheSerialDoc() {
        com.fis.configengine.service.DocGridAttrService gridService = mock(com.fis.configengine.service.DocGridAttrService.class);
        DocWorkflowSupport workflow = (DocWorkflowSupport) ReflectionTestUtils.getField(progress, "workflow");
        ReflectionTestUtils.setField(progress, "gridAttrService", gridService);
        exec.set("serial-progress.type-grids", "1:SERIAL_LOT,2:SERIAL,3:SERIAL");
        exec.set("serial-progress.part-grids", "3:SERIAL_PART");
        DocHeader pnk = DocHeader.builder().docHeaderId(1L).docNo("PNK-1").docTypeCode("PNK").direction("IMPORT")
                .status(1).build();
        DocHeader nhvk = DocHeader.builder().docHeaderId(50L).docTypeCode("NHVK").status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PNK-1"), any()))
                .thenReturn(List.of(nhvk));
        when(workflow.getAttrs(nhvk)).thenReturn(Map.of("ACTUAL_QTY", "5"));

        // Không đổi số lượng (2 dòng: 3 + 2): giữ serial
        Map<String, List<Map<String, String>>> same = Map.of("GOODS",
                List.of(row("ACTUAL_QTY", "3"), row("ACTUAL_QTY", "2")));
        rules.onVoucherSaved(pnk, same);
        org.mockito.Mockito.verifyNoInteractions(gridService);

        rules.onVoucherSaved(pnk, Map.of("GOODS", List.of(row("ACTUAL_QTY", "4"))));
        verify(gridService).replaceGridAttrs(org.mockito.ArgumentMatchers.eq(50L), argThat(m ->
                m.keySet().containsAll(List.of("SERIAL", "SERIAL_LOT", "SERIAL_PART"))
                        && m.values().stream().allMatch(List::isEmpty)));
        verify(attrService).upsertAttrs(50L, Map.of("ACTUAL_QTY", "4", "SERIAL_ENTERED_QTY", "0",
                "SERIAL_PROGRESS", "DangNhap"));

        rules.onVoucherDeleted(pnk, "tester");
        assertThat(nhvk.getStatus()).isZero();
        verify(headers).save(nhvk);
    }

    /** B5 (nhap-hang-vao-kho.md:124): PNK Từ chối ⇒ chứng từ serial lưu Hủy theo phiếu; gửi lại ⇒ tính lại theo serial. */
    @Test
    void rejectedReceiptMarksItsSerialDocCancelledAndResubmittingRecomputes() {
        DocWorkflowSupport workflow = (DocWorkflowSupport) ReflectionTestUtils.getField(progress, "workflow");
        exec.set("serial-progress.type-grids", "1:SERIAL_LOT,2:SERIAL,3:SERIAL");
        DocHeader pnk = DocHeader.builder().docHeaderId(1L).docNo("PNK-1").docTypeCode("PNK").direction("IMPORT")
                .status(1).approvalStatus("TuChoi").build();
        DocHeader nhvk = DocHeader.builder().docHeaderId(50L).docNo("NHVK-7").docTypeCode("NHVK").voucherNo("PNK-1")
                .status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PNK-1"), any()))
                .thenReturn(List.of(nhvk));
        when(workflow.getAttrs(nhvk)).thenReturn(Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "1",
                "SERIAL_PROGRESS", "HoanThanh"));
        when(workflow.getGridAttrs(50L)).thenReturn(Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"))));

        progress.onVoucherStatusChanged(pnk);
        verify(attrService).upsertAttrs(50L, Map.of("SERIAL_PROGRESS", "HuyTheoPhieu"));

        when(workflow.getAttrs(nhvk)).thenReturn(Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "1",
                "SERIAL_PROGRESS", "HuyTheoPhieu"));
        pnk.setApprovalStatus("ChoDuyet");
        progress.onVoucherStatusChanged(pnk);
        verify(attrService).upsertAttrs(50L, Map.of("SERIAL_PROGRESS", "HoanThanh"));

        // Không đổi gì ⇒ không ghi
        org.mockito.Mockito.clearInvocations(attrService);
        when(workflow.getAttrs(nhvk)).thenReturn(Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "1",
                "SERIAL_PROGRESS", "HoanThanh"));
        progress.onVoucherStatusChanged(pnk);
        org.mockito.Mockito.verifyNoInteractions(attrService);
        assertThat(DocSerialProgress.releasesSerials("TuChoi")).isTrue();
        assertThat(DocSerialProgress.releasesSerials("DaHuy")).isTrue();
        assertThat(DocSerialProgress.releasesSerials("DaDuyet")).isFalse();
    }

    @Test
    void approvingAReceiptIsBlockedWhileItsSerialDocIsStillInProgressWhenTheRuleIsOn() {
        // G-06 (hanx chốt 30/10): Phê duyệt PNK bị chặn khi NHVK của phiếu còn Đang nhập; đủ serial thì duyệt được
        DocWorkflowSupport workflow = (DocWorkflowSupport) ReflectionTestUtils.getField(progress, "workflow");
        exec.set("serial-progress.type-grids", "1:SERIAL_LOT,2:SERIAL,3:SERIAL");
        DocHeader pnk = DocHeader.builder().docHeaderId(1L).docNo("PNK-1").docTypeCode("PNK").direction("IMPORT")
                .status(1).build();
        DocHeader nhvk = DocHeader.builder().docHeaderId(50L).docNo("NHVK-7").docTypeCode("NHVK").voucherNo("PNK-1")
                .status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PNK-1"), any()))
                .thenReturn(List.of(nhvk));
        when(workflow.getAttrs(nhvk)).thenReturn(Map.of("SERIAL_TYPE", "2", "ACTUAL_QTY", "3"));
        when(workflow.getGridAttrs(50L)).thenReturn(Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"))));

        // Luật tắt (chưa khai AP_DOMAIN): như cũ
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnk)).doesNotThrowAnyException();

        DocBranchKinds kinds = mock(DocBranchKinds.class);
        when(kinds.on(DocBranchKinds.Rule.APPROVE_BLOCK_SERIAL_IN_PROGRESS)).thenReturn(true);
        ReflectionTestUtils.setField(rules, "branchKinds", kinds);
        assertThatThrownBy(() -> rules.requireSerialCompleteForApproval(pnk))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.approveInProgress:PNK-1");
        assertThat(progress.inProgressOfVoucher(pnk)).containsExactly("NHVK-7 (1/3)");

        // Đủ serial ⇒ duyệt được
        when(workflow.getGridAttrs(50L)).thenReturn(Map.of("SERIAL", List.of(row("SERIAL_NO", "TB-1"),
                row("SERIAL_NO", "TB-2"), row("SERIAL_NO", "TB-3"))));
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnk)).doesNotThrowAnyException();

        // Phiếu không có chứng từ serial (Lương thực): không ảnh hưởng
        DocHeader pnkLt = DocHeader.builder().docHeaderId(2L).docNo("PNK-LT").docTypeCode("PNK").direction("IMPORT")
                .status(1).build();
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnkLt)).doesNotThrowAnyException();
        // Chiều xuất: không áp
        DocHeader export = DocHeader.builder().docHeaderId(3L).docNo("PNK-1").docTypeCode("PXK").direction("EXPORT")
                .status(1).build();
        assertThatCode(() -> rules.requireSerialCompleteForApproval(export)).doesNotThrowAnyException();
    }

    @Test
    void approvingAReceiptOfASerialProcessIsBlockedWhenNoSerialDocExistsYetWhenTheRuleIsOn() {
        // G-06 mở rộng (phase L): phiếu của quy trình khai IMPORT_SERIAL_VOUCHER_DOC_TYPE mà chưa lập NHVK nào ⇒ chặn duyệt
        DocHeader pnk = DocHeader.builder().docHeaderId(1L).docNo("PNK-VT").docTypeCode("PNK").direction("IMPORT")
                .processKey("NHAP_VT_DTHAU").status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PNK-VT"), any()))
                .thenReturn(List.of());
        DocBranchKinds kinds = mock(DocBranchKinds.class);
        ReflectionTestUtils.setField(rules, "branchKinds", kinds);
        when(kinds.serialVoucherDocTypes("NHAP_VT_DTHAU")).thenReturn(java.util.Set.of("PNK"));

        // Luật tắt: như cũ
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnk)).doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.APPROVE_BLOCK_SERIAL_MISSING)).thenReturn(true);
        assertThatThrownBy(() -> rules.requireSerialCompleteForApproval(pnk))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.approveMissing:PNK-VT");

        // Quy trình không khai (Lương thực) / loại phiếu khác / chiều xuất: không áp
        DocHeader pnkLt = DocHeader.builder().docHeaderId(2L).docNo("PNK-LT").docTypeCode("PNK").direction("IMPORT")
                .processKey("NHAP_LTM_DTHAU").status(1).build();
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnkLt)).doesNotThrowAnyException();
        DocHeader lnk = DocHeader.builder().docHeaderId(3L).docNo("LNK-VT").docTypeCode("LNK").direction("IMPORT")
                .processKey("NHAP_VT_DTHAU").status(1).build();
        assertThatCode(() -> rules.requireSerialCompleteForApproval(lnk)).doesNotThrowAnyException();
        DocHeader export = DocHeader.builder().docHeaderId(4L).docNo("PNK-VT").docTypeCode("PNK").direction("EXPORT")
                .processKey("NHAP_VT_DTHAU").status(1).build();
        assertThatCode(() -> rules.requireSerialCompleteForApproval(export)).doesNotThrowAnyException();

        // Đã lập NHVK (kể cả 0 serial): luật Đang nhập lo, luật thiếu không chặn
        DocHeader nhvk = DocHeader.builder().docHeaderId(50L).docNo("NHVK-9").docTypeCode("NHVK").voucherNo("PNK-VT")
                .status(1).build();
        when(headers.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PNK-VT"), any()))
                .thenReturn(List.of(nhvk));
        assertThatCode(() -> rules.requireSerialCompleteForApproval(pnk)).doesNotThrowAnyException();
    }
}
