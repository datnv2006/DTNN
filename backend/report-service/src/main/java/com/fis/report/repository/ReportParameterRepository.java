package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportParameter;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReportParameterRepository extends BaseRepository<ReportParameter, Long> {

    List<ReportParameter> findByReportConfigIdAndStatusOrderByPositionXAscPositionYAsc(Long reportConfigId, Integer status);

    List<ReportParameter> findByReportConfigIdAndStatus(Long reportConfigId, Integer status);

    boolean existsByReportConfigIdAndHiddenNameIgnoreCase(Long reportConfigId, String hiddenName);

    /**
     * Trùng tên biến chỉ tính tham số CÒN HIỆU LỰC — xóa tham số là xóa mềm (STATUS=0), tính cả bản đã xóa thì
     * tên biến bị chiếm vĩnh viễn, không thêm lại được.
     */
    boolean existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(Long reportConfigId, String hiddenName, Integer status);

    boolean existsByReportConfigIdAndHiddenNameIgnoreCaseAndReportParameterIdNot(Long reportConfigId, String hiddenName, Long reportParameterId);

    /** Đếm tham số đang dùng một nguồn API (để chặn xóa nguồn API). */
    long countByReportApiIdAndStatus(Long reportApiId, Integer status);

    /** Tìm tham số theo mã ẩn (hiddenName) trong 1 báo cáo — cho refresh-by/thực thi. */
    Optional<ReportParameter> findFirstByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(Long reportConfigId, String hiddenName, Integer status);

    /** Tìm tham số khác đang chiếm cùng vị trí (để cảnh báo / đổi chỗ). */
    Optional<ReportParameter> findFirstByReportConfigIdAndPositionXAndPositionYAndStatusAndReportParameterIdNot(
            Long reportConfigId, Integer positionX, Integer positionY, Integer status, Long reportParameterId);
}
