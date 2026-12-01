package com.business.common.model.response;

import com.business.common.dto.SyncSupplierDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Response trả về cho FE khi đọc {@code SYNC_SUPPLIER}.
 *
 * <p>Bảng phẳng (không có cây cha-con / không join), response chỉ bọc
 * {@link SyncSupplierDto} để giữ chỗ nếu sau này cần thêm trường dẫn xuất
 * (vd {@code contractCount}) mà không phải đổi chữ ký FE.</p>
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncSupplierResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Toàn bộ cột của bảng. */
    private SyncSupplierDto supplier;
}