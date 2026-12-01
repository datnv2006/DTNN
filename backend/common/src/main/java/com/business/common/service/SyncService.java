package com.business.common.service;

import com.business.common.dto.SyncContractDto;
import com.business.common.enums.SyncType;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * API điều phối đọc dữ liệu đồng bộ theo {@link SyncType} — mỗi type ứng với một bảng {@code SYNC_*}.
 *
 * @author system
 */
public interface SyncService {

    /** Lấy toàn bộ bản ghi của bảng ứng với {@code type}. */
    List<Object> getAll(SyncType type);

    /** Lấy một bản ghi theo id. Không thấy → {@code 404}. */
    Object getById(SyncType type, Long id);

    /**
     * Tra hợp đồng theo số hợp đồng ({@code CONTRACT_NO}, UNIQUE), nhiều số một lần — cho nơi chỉ giữ số
     * hợp đồng (vd chứng từ) mà không muốn tải cả bảng như {@link #getAll}.
     *
     * <p>Chỉ trả phần thông tin hợp đồng (không kèm hàng hóa / chỉ tiêu), {@code repIdNo} đã mask như
     * {@code /sync/CONTRACT/{id}}. Số trống / null bị bỏ qua; số không có trong bảng thì không có trong kết quả.</p>
     */
    Map<String, SyncContractDto> findContractsByNo(Collection<String> contractNos);
}
