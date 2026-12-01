package com.business.common.model.response;

import com.business.common.dto.SyncAreaDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Response trả về cho FE khi đọc {@code SYNC_AREA}.
 *
 * <p>Gồm {@link SyncAreaDto} đầy đủ + 2 trường phẳng {@code parentName} /
 * {@code parentCode} để hiển thị cây địa bàn (vd bảng "Tỉnh / Huyện / Xã") mà
 * không cần FE tự nối. Trường cha để {@code null} nếu địa bàn gốc (không có cha).</p>
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncAreaResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Toàn bộ cột của bảng. */
    private SyncAreaDto area;

    /** Tên địa bàn cha — {@code null} nếu là gốc. */
    private String parentName;

    /** Mã địa bàn cha — {@code null} nếu là gốc. */
    private String parentCode;
}
