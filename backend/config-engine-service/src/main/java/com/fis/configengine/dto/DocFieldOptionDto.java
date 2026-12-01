package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một lựa chọn của ô chọn (SELECT) trên form động, lấy từ nguồn {@code SQL}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFieldOptionDto {
    private String value;
    private String label;
    private String parentId;
    private Boolean selectable;
    /** Cấp kho của nút (BRANCH/SITE/BUILDING/COMPARTMENT/LOT) — tuỳ chọn, nguồn SQL khai cột {@code WH_LEVEL}; để giao diện vẽ icon theo cấp. */
    private String level;
    /** Nhóm của node (cột SQL {@code SELECT_GROUP}); cây chọn nhiều chỉ giữ node cùng nhóm. Null = không phân nhóm. */
    private String selectGroup;
    /** Dòng phụ của gợi ý (cột SQL {@code DESCRIPTION}) — hiện dưới nhãn và được tính khi tìm. Null = không có. */
    private String description;
    /** Sắc thái hiển thị của giá trị (cột SQL {@code TONE}: SUCCESS/DANGER/WARN/INFO), vd Kết luận Đạt xanh, Không đạt đỏ. Null = mặc định. */
    private String tone;
}
