package com.fis.report.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một node trên cây menu của phân hệ báo cáo.
 *
 * <p>{@code type = GROUP} là nhóm báo cáo ({@code REPORT_GROUP}), có {@code children}.
 * {@code type = REPORT} là lá — {@code code} chính là {@code REPORT_CONFIG.code}, cũng là mã
 * chức năng dùng để phân quyền, và là tham số đường dẫn {@code /report/viewer/:code} bên FE.</p>
 *
 * <p>Cây này ĐÃ lọc theo quyền của người gọi nên chỉ mang {@code code}/{@code name} — không kèm
 * cấu hình nhạy cảm (chuỗi kết nối, JRXML, script validate).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportMenuNodeDto {

    /** GROUP hoặc REPORT. */
    private String type;

    /** Mã nhóm (GROUP) hoặc mã báo cáo (REPORT). */
    private String code;

    private String name;

    /** Chỉ có ở GROUP. Node REPORT để null cho FE khỏi phải phân biệt rỗng với không có. */
    private List<ReportMenuNodeDto> children;
}
