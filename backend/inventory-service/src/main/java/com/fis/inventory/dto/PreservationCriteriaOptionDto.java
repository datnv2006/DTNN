package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một chỉ tiêu của Danh mục chỉ tiêu sổ bảo quản được nạp vào Mục 2 modal "Ghi chép bảo quản".
 *
 * <p>Đặc tả {@code So-bao-quan.md} 30/09: chọn Loại kiểm tra → nạp chỉ tiêu đang hiệu lực khớp
 * Loại hàng + Tên hàng của sổ và Loại kiểm tra, gom theo Loại chỉ tiêu.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationCriteriaOptionDto {

    private Long criteriaId;
    private String criteriaCode;
    private String criteriaName;
    /** SO / CHUOI / DATE / YES/NO / LIST-1 / LIST-N / CHECKBOX (mã cũ NUMBER / TEXT / BOOL / DROPDOWN / MULTISELECT / CHECKLIST) — quyết định ô nhập giá trị. */
    private String dataType;
    private String measureUnit;
    private String checkType;
    /** 0 Cảm quan / 1 Kỹ thuật / 2 Hóa lý (mã cũ CAM_QUAN / KY_THUAT / HOA_LY); null với dữ liệu cũ chưa khai (FE tự xếp nhóm theo kiểu dữ liệu). */
    private String indicatorType;
    /** Yêu cầu = Mô tả của chỉ tiêu. */
    private String requirement;
    /** Giá trị khai sẵn cho kiểu danh sách. */
    private List<ValueOption> values;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ValueOption {
        private String code;
        private String label;
    }
}
