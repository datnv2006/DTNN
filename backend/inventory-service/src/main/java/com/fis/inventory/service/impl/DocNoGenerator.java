package com.fis.inventory.service.impl;

import com.business.common.dto.DocNumberingRequest;
import com.business.common.service.DocNumberingService;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Sinh số chứng từ của inventory-service — ỦY QUYỀN cho bộ cấp số dùng chung
 * {@link DocNumberingService} ở thư viện {@code common} (anh Hà 06/10: một bộ cho mọi service, đọc
 * {@code DOC_TYPE.NUMBERING_RULE} + {@code DOC_NO_COUNTER}, ngữ cảnh người lập ở view
 * {@code V_DOC_NO_USER_CONTEXT}).
 *
 * <p>Giữ nguyên chữ ký cũ cho các màn đang gọi (Sổ bảo quản…): số đếm theo Chi cục của VỊ TRÍ KHO
 * ({@code branchId}) và {@code {ChiCuc}} theo mã Chi cục đó — không theo đơn vị người lập, vì sổ thuộc về
 * kho chứ không thuộc người lập. {@code {Phong}} nay lấy theo người lập qua view (trước đây luôn bị bỏ).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocNoGenerator {

    private final DocNumberingService docNumberingService;

    /**
     * Cấp số mới cho một chứng từ.
     *
     * @param docTypeCode   mã loại chứng từ, vd BBKTKHO
     * @param branchId      khóa Chi cục (nút BRANCH của cây kho) — mỗi chi cục một dãy số riêng
     * @param branchCode    mã Chi cục, điền vào {ChiCuc}
     * @return số chứng từ đã sinh, hoặc {@code null} nếu thiếu dữ liệu để cấp số
     */
    public String next(String docTypeCode, Long branchId, String branchCode) {
        return next(docTypeCode, branchId, branchCode, null);
    }

    /**
     * Bản có mã phòng truyền tay cho {@code {Phong}}; để {@code null} thì lấy Phòng của người lập qua view.
     */
    public String next(String docTypeCode, Long branchId, String branchCode, String departmentCode) {
        if (docTypeCode == null || docTypeCode.isBlank() || branchId == null) {
            log.warn("Không cấp được số chứng từ: docTypeCode={}, branchId={}", docTypeCode, branchId);
            return null;
        }
        DocNumberingRequest.DocNumberingRequestBuilder request = DocNumberingRequest.builder()
                .docTypeCode(docTypeCode)
                .username(CoreUtils.getUsername())
                .counterUnitId(branchId);
        if (branchCode != null && !branchCode.isBlank()) {
            request.token("ChiCuc", branchCode);
        }
        if (departmentCode != null && !departmentCode.isBlank()) {
            request.token("Phong", departmentCode);
        }
        return docNumberingService.next(request.build());
    }
}
