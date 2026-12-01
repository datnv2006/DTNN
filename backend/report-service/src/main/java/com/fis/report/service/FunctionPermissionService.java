package com.fis.report.service;

import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;

/**
 * Quyền chức năng báo cáo: <b>đăng nhập là đủ quyền</b> (hanx chốt 2026-10-28, cùng chính sách chung
 * "có token là gọi được mọi API").
 *
 * <p>Trước đây lớp này đọc claim {@code report_functions} của JWT và lọc menu / danh sách báo cáo / chặn
 * export theo mã được cấp. Không còn lọc: người gọi đã qua xác thực của fis-security (hoặc service-to-service
 * có token) thì thấy và dùng được mọi báo cáo. Quy tắc nghiệp vụ KHÔNG đổi và không nằm ở đây: người ký
 * đúng bước ({@code requireAssignee}), phạm vi đơn vị của Báo cáo chất lượng, chủ sở hữu bản lập.</p>
 *
 * <p>Giữ lại các hàm {@code require/canAccess/grantedCodes} để mọi chỗ gọi (controller, menu, tải file xuất)
 * đi qua MỘT điểm chính sách; nếu sau này cần phân quyền lại thì chỉ sửa ở đây.</p>
 */
@Service
public class FunctionPermissionService {

    /** @return luôn {@code Optional.empty()} = không giới hạn (cho phép tất cả). */
    public Optional<Set<String>> grantedCodes() {
        return Optional.empty();
    }

    /** Luôn {@code true}: đăng nhập là đủ quyền dùng mọi chức năng báo cáo. */
    public boolean canAccess(String code) { // NOSONAR java:S1172 - chữ ký giữ cho ~29 caller (controller/menu/export), chính sách chỉ đổi ở đây
        return true;
    }

    /** Luôn cho qua (không ném lỗi) — xem mô tả lớp. */
    public void require(String code) {
        // đăng nhập là đủ quyền: không có gì để chặn
    }
}
