package com.fis.inventory.service;

import com.fis.inventory.dto.QualityMonthlyFilterOptionsDto;
import com.fis.inventory.dto.QualityMonthlyImportResultDto;
import com.fis.inventory.dto.QualityMonthlyListDto;
import com.fis.inventory.dto.QualityMonthlyLocationNodeDto;
import com.fis.inventory.dto.QualityMonthlyMetaDto;
import com.fis.inventory.dto.QualityMonthlyPeriodsDto;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.dto.QualityMonthlyTreeDto;
import com.fis.inventory.model.request.QualityMonthlyResultFilterRequest;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Màn "Import báo cáo chất lượng theo tháng" (Quản lý chất lượng hàng): kết quả kiểm tra chất lượng theo Ngăn/lô × kỳ
 * Tháng/Năm, vào CHỈ bằng "Nhập từ file". Không có Thêm mới, không duyệt; Sửa / Xóa (cứng) từng dòng.
 */
public interface QualityMonthlyResultService {

    /** Khai báo mẫu (cột, tiêu đề nhiều tầng) + mã Kết luận — FE vẽ bảng và popup từ đây. */
    QualityMonthlyMetaDto getMeta();

    /** Cây Loại hàng (Bộ/ngành quản lý có BTC) › Tên hàng đã có mẫu import. */
    QualityMonthlyTreeDto getTree();

    /** Các Năm có dữ liệu của tên hàng (gộp năm hiện tại) và kỳ mới nhất có dữ liệu. */
    QualityMonthlyPeriodsDto getPeriods(Long goodsId);

    /** Giá trị có trong dữ liệu của tên hàng — nguồn combobox Lọc nâng cao. */
    QualityMonthlyFilterOptionsDto getFilterOptions(Long goodsId);

    /** Bảng dữ liệu của một kỳ (không phân trang), đã áp ô tìm nhanh + Lọc nâng cao. */
    QualityMonthlyListDto search(QualityMonthlyResultFilterRequest filter);

    QualityMonthlyResultDto getById(Long id);

    /** Sửa vị trí lưu kho + giá trị cột nhập + thời điểm kiểm tra + ghi chú; kỳ / mẫu / tên hàng không đổi. */
    QualityMonthlyResultDto update(QualityMonthlyResultDto dto);

    /** Xóa cứng bản ghi và giá trị của nó. */
    void delete(Long id);

    /** Cây "Đơn vị/vị trí lưu kho" của popup Cập nhật: chỉ Ngăn/lô đang chứa hàng của mẫu + vị trí đang lưu. */
    List<QualityMonthlyLocationNodeDto> getLocations(Long goodsId, Long includeWarehouseId);

    /** File mẫu của tên hàng: sheet nhập + DM kho + DM chỉ tiêu chất lượng + DM kết luận. */
    byte[] importTemplate(Long goodsId);

    /** Tên file mẫu của tên hàng, vd {@code Mau-import-ket-qua-kiem-tra-gao.xlsx}. */
    String importTemplateFileName(Long goodsId);

    /** Nhập từ file cho kỳ {@code month}/{@code year} — nhập tất cả hoặc không. */
    QualityMonthlyImportResultDto importFile(MultipartFile file, Long goodsId, Integer month, Integer year);

    /** Xuất đúng bảng của kỳ đang xem (theo điều kiện lọc), kèm tên file gợi ý ở {@link #exportFileName}. */
    byte[] exportList(QualityMonthlyResultFilterRequest filter);

    /** Tên file xuất: {@code Import-bao-cao-chat-luong-<TenHangKhongDau>-T<MM>-<YYYY>.xlsx}. */
    String exportFileName(QualityMonthlyResultFilterRequest filter);
}
