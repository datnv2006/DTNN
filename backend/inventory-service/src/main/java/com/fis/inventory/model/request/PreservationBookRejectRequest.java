package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body popup "Từ chối" của Sổ theo dõi bảo quản — chỉ có lý do.
 *
 * <p>Khối chứng từ (có class từ chối riêng) đã gỡ khỏi module 2026-09-22; giữ class riêng cho sổ
 * bảo quản không phải một {@code DOC_HEADER}, và khối chứng từ đang được refactor liên tục (class
 * này vốn tên {@code BusinessMinutesRejectRequest}, đổi tên ngày 17/09 làm vỡ controller bên này).
 * Một class 3 dòng rẻ hơn việc màn Sổ bảo quản vỡ theo mỗi lần khối đó đổi tên.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PreservationBookRejectRequest {

    private String reason;
}
