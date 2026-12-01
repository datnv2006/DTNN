package com.fis.configengine.service;

import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.request.OpeningBalanceSaveRequest;
import com.fis.configengine.model.response.OpeningBalanceDto;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Màn Hệ thống › Số dư khởi tạo (md {@code nhap-hang/luu-kho/so-du-khoi-tao.md}). */
public interface OpeningBalanceService {

    /** Mốc khởi tạo, trạng thái chốt và toàn bộ dòng số dư. */
    OpeningBalanceDto get();

    /** Vị trí kho (Điểm kho → Lô) + mặt hàng DTQG cho ô chọn. */
    OpeningBalanceDto.Options options();

    /** Lưu cả màn (thay toàn bộ dòng) — chỉ khi chưa chốt; ghi thẳng vào tồn kho. */
    OpeningBalanceDto save(OpeningBalanceSaveRequest request);

    /** Chốt số: một chiều, sau đó khóa hẳn (BA vòng 9 Q18). */
    OpeningBalanceDto lock();

    /** File mẫu Excel. */
    byte[] template();

    /** Đọc file Excel → dòng cho lưới (chưa ghi); kiểm như khi lưu, lỗi thì chặn cả file. */
    List<OpeningBalanceLine> importFile(MultipartFile file);
}
