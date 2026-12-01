package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Ô Số QĐ khoá theo mã nhánh khi mở chứng từ ở BẤT KỲ đâu (danh sách, tra cứu, cây) — BA chốt vòng 8 Q3. Cây đã khoá ô khi
 * lập / xem từ node; mở từ danh sách thì FE chỉ biết qua {@code /render}. Cùng phạm vi với luật BE
 * {@code BRANCH_KEY_LOCK} ({@link DocBranchKeyService#requireSameBranch}): chứng từ chiều nhập đã có mã nhánh, các trường
 * liên kết vai {@code DECISION} đang có giá trị. Không khai mã chứng từ / tên trường nào.
 */
@Component
@RequiredArgsConstructor
public class DocBranchFieldLock {

    private final DocBranchKinds branchKinds;
    private final DocFieldLinkSync fieldLinkSync;

    /**
     * Khoá trường cần khoá trên form của {@code doc}; rỗng khi không áp (chiều xuất, chưa có mã nhánh, luật tắt, QDNH chưa
     * ban hành — khoá chỉ cho chứng từ lập dưới nhánh, QĐ Dự thảo vẫn đổi được Số văn bản căn cứ: 0-thiet-ke-tong-quan.md
     * §4.4.1 / dòng 400, quan-ly-van-ban.md chỉ khoá sau Gửi duyệt).
     */
    public List<String> lockedFields(DocHeader doc, Map<String, String> attrs) {
        if (doc == null || attrs == null || doc.getBranchKey() == null || doc.getBranchKey().isBlank()
                || !AppConstants.Direction.IMPORT.equals(doc.getDirection())
                || DocExecutionStatusService.unissuedImportDecision(doc)
                || !branchKinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)) {
            return List.of();
        }
        return fieldLinkSync.linkFieldKeys(doc.getDocTypeCode(), doc.getDirection(), attrs,
                AppConstants.ExecutionStatus.DECISION_LINK_TYPE);
    }
}
