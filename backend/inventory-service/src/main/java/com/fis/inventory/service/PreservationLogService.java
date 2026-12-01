package com.fis.inventory.service;

import com.fis.inventory.dto.PreservationCriteriaOptionDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.model.request.PreservationIncidentRequest;

import java.util.List;

/**
 * Ghi chép bảo quản (nhật ký) của Sổ theo dõi bảo quản — modal "Ghi chép bảo quản" của đặc tả
 * {@code So-bao-quan.md} 30/09: mỗi lần ghi gồm thông tin chung + kết quả từng chỉ tiêu.
 */
public interface PreservationLogService {

    /** Nhật ký của một sổ theo thứ tự thêm, kèm kết quả từng chỉ tiêu. */
    List<PreservationLogDto> getLogs(Long bookId);

    /**
     * Thêm một lần ghi chép. Chỉ thêm được khi bìa đang Dự thảo (đang lập sổ) hoặc sổ Đã duyệt +
     * Đã mở; sổ Đã đóng / Chờ duyệt / Từ chối thì chặn.
     */
    PreservationLogDto addLog(Long bookId, PreservationLogDto dto);

    /** Sửa một lần ghi chép — chỉ khi bìa còn Dự thảo (màn Xem khóa toàn bộ nhật ký). */
    PreservationLogDto updateLog(Long bookId, Long logId, PreservationLogDto dto);

    /** Xóa một lần ghi chép — chỉ khi bìa còn Dự thảo. */
    void deleteLog(Long bookId, Long logId);

    /**
     * Ký số một dòng nhật ký ("Ký số ngay", So-bao-quan.md dòng 114) — ký độc lập với phê duyệt cấp sổ.
     * Mã PIN chỉ bắt buộc nhập, chưa có dịch vụ ký số thật để kiểm, và KHÔNG lưu.
     */
    PreservationLogDto signLog(Long bookId, Long logId, String pin);

    /**
     * Chỉ tiêu nạp vào Mục 2 của modal theo Loại hàng + Tên hàng của sổ và Loại kiểm tra.
     *
     * @param checkType mã Loại kiểm tra; {@code DOT_XUAT} hoặc rỗng = lấy tất cả chỉ tiêu của loại hàng
     */
    List<PreservationCriteriaOptionDto> getCriteria(Long goodsCategoryId, Long goodsId, String checkType);

    /** Hủy ghi chép đã ký (So-bao-quan.md 12/10) — bắt buộc lý do, tối đa 1000 ký tự; dòng chuyển Đã hủy, chỉ còn Xem. */
    PreservationLogDto cancelLog(Long bookId, Long logId, String reason);

    /**
     * Popup "Nhập kết quả xử lý sự cố" (So-bao-quan.md 21/10) — chỉ dòng có sự cố, chưa hủy. Lưu Phạm vi xử lý, Hình thức
     * trình (khi Ngoài thẩm quyền Chi cục), Kết quả xử lý, file đính kèm → dòng chuyển Đã xử lý. Nhập lại được (ghi đè).
     */
    PreservationLogDto saveIncident(Long bookId, Long logId, PreservationIncidentRequest request);
}
