package com.fis.report.service;

import com.fis.report.dto.ReportMenuNodeDto;

import java.util.List;

/**
 * Dựng cây menu của phân hệ báo cáo: nhóm ({@code REPORT_GROUP}) lồng nhau, lá là báo cáo
 * ({@code REPORT_CONFIG}). Đăng nhập là đủ quyền: không lọc theo quyền chức năng.
 */
public interface ReportMenuService {

    /**
     * @return cây menu đầy đủ, đã cắt nhóm rỗng (hanx 28/10: bỏ lọc theo report_functions).
     */
    List<ReportMenuNodeDto> build();

    /**
     * Cây menu ĐẦY ĐỦ (vẫn cắt nhóm rỗng), cùng kết quả với {@link #build()}. Cho category-service gộp sidebar.
     */
    List<ReportMenuNodeDto> buildAll();
}
