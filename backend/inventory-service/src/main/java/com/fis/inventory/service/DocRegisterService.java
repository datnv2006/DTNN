package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.DocRegisterDto;
import com.fis.inventory.dto.DocRegisterImportResultDto;
import com.fis.inventory.dto.DocRegisterOptionsDto;
import com.fis.inventory.dto.DocRegisterTreeDto;
import com.fis.inventory.model.request.DocRegisterFilterRequest;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Nghiệp vụ màn "Quản lý chứng thư" (DOC_REGISTER) — danh mục chứng từ chất lượng: chứng thư giám định, phiếu an toàn
 * thực phẩm và các loại giấy tờ khai thêm ở Danh mục chứng từ. Không có luồng biên bản; Xóa là xóa MỀM (Hiệu lực → Hết
 * hiệu lực), bản ghi Hết hiệu lực chỉ còn Xem.
 */
public interface DocRegisterService {

    /** Tìm kiếm có phân trang (ô tìm nhanh + 8 điều kiện Lọc nâng cao + nút cây). */
    PageableResponse<DocRegisterDto> search(SearchRequest<DocRegisterFilterRequest> request);

    /** Chi tiết một chứng thư, kèm danh sách tệp đính kèm. */
    DocRegisterDto getById(Long id);

    /** Thêm mới — Chi cục tự điền theo tài khoản đăng nhập, Ngày ký hợp đồng theo Số hợp đồng, Trạng thái = Hiệu lực. */
    DocRegisterDto create(DocRegisterDto dto);

    /** Cập nhật — chặn khi bản ghi Hết hiệu lực. Chi cục, Ngày ký (khi không đổi hợp đồng) và Trạng thái giữ nguyên. */
    DocRegisterDto update(DocRegisterDto dto);

    /** Xóa mềm: Trạng thái 1 → 0; chặn khi đã Hết hiệu lực. */
    void delete(Long id);

    /** Cây Loại hàng / Tên hàng kèm số lượng chứng thư. */
    DocRegisterTreeDto getTree();

    /** Trọn bộ nguồn combobox của màn (form Thêm/Sửa + Lọc nâng cao). */
    DocRegisterOptionsDto getOptions();

    /** Xuất danh sách ra Excel theo đúng điều kiện lọc hiện hành (không phân trang). */
    byte[] exportList(SearchRequest<DocRegisterFilterRequest> request);

    /** File Excel mẫu để nhập. */
    byte[] importTemplate();

    /** Nhập từ file .xlsx/.xls/.csv — từng dòng: dòng đúng được thêm, dòng sai bị bỏ qua kèm lý do. */
    DocRegisterImportResultDto importFile(MultipartFile file, List<MultipartFile> attachments);
}
