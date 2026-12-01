package com.fis.category.service;

import com.fis.category.dto.DocTypeDto;
import com.fis.category.entity.DocType;
import com.fis.category.model.request.DocTypeFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author system
 * @since 2026-07-28
 */
public interface DocTypeService extends BaseService<DocType, Long> {

    DocTypeDto getDocTypeById(Long id);

    DocTypeDto getDocTypeByCode(String code);

    PageableResponse<DocTypeDto> searchDocTypes(SearchRequest<DocTypeFilterRequest> request);

    DocTypeDto addNewDocType(DocTypeDto dto);

    DocTypeDto updateDocType(DocTypeDto dto);

    void deleteDocType(Long id);

    List<DocTypeDto> importExcel(MultipartFile file);

    byte[] exportToExcel(SearchRequest<DocTypeFilterRequest> request);

    byte[] downloadTemplate();

    /**
     * Lưu PHẦN CẤU HÌNH của chứng từ đã có (màn Hệ thống › Cấu hình chứng từ). Thông tin chung chỉ đọc:
     * request mang giá trị khác DB thì bị chặn. Chứng từ Hết hiệu lực không lưu được.
     */
    DocTypeDto updateDocTypeConfig(DocTypeDto dto);

    /**
     * Chứng từ có thể làm ĐÍCH nhân bản cấu hình từ {@code sourceCode}: Hiệu lực, khác chứng từ gốc,
     * chưa có cấu hình.
     */
    List<DocTypeDto> listCopyTargets(String sourceCode);

    /**
     * Sao chép phần cấu hình của {@code sourceCode} sang chứng từ ĐÃ CÓ {@code targetCode}. Không tạo
     * chứng từ mới, không đổi thông tin chung của đích, không ghi đè đích đã có cấu hình.
     */
    DocTypeDto copyDocTypeConfig(String sourceCode, String targetCode);

    /**
     * Xóa sạch cache in-memory của DocType. Dùng khi dữ liệu DOC_TYPE* bị sửa
     * ngoài luồng service (ví dụ sửa DB trực tiếp) để không phải restart service.
     */
    void refreshCache();

    /**
     * Trả danh sách biểu mẫu gọn (code, name, status, description) — KHÔNG kèm
     * configCount, KHÔNG loadFullConfig. Dùng cho sidebar/cây biểu mẫu hệ thống
     * nơi chỉ cần hiển thị tên + mã, tránh 5 COUNT query dư thừa.
     */
    List<DocTypeDto> listDocTypesLite();
}
