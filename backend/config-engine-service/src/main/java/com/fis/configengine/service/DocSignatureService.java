package com.fis.configengine.service;

import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.entity.DocSignature;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * Nghiệp vụ Chữ ký của chứng từ dùng chung (DOC_SIGNATURE) — thủ kho, KTV bảo quản, kế toán
 * trưởng, lãnh đạo chi cục… Cùng cơ chế thay-thế-toàn-bộ như {@code DOC_PARTY}.
 */
public interface DocSignatureService extends BaseService<DocSignature, Long> {

    /** Lấy danh sách chữ ký theo chứng từ chủ */
    List<DocSignatureDto> getSignatures(Long docHeaderId);

    /** Thay thế toàn bộ chữ ký theo chứng từ chủ (xóa cũ, ghi lại mới) */
    void replaceSignatures(Long docHeaderId, List<DocSignatureDto> signatures);
}
