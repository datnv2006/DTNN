package com.fis.report.service;

import com.fis.report.dto.ReportQualityUnitDto;

import java.util.List;
import java.util.Optional;

/**
 * Đơn vị của người dùng và cây đơn vị {@code SYNC_ORG_UNIT} cho màn Báo cáo chất lượng: xác định đơn vị lập,
 * phạm vi dữ liệu được xem, và quan hệ cấp trên – cấp dưới.
 *
 * <p>DÙNG CHUNG cho mọi báo cáo chất lượng (gạo nhập kho, thóc nhập kho…), không riêng báo cáo nào.</p>
 */
public interface ReportQualityScopeService {

    /** Đơn vị lập báo cáo của người đang đăng nhập; không xác định được thì ném lỗi "chưa được gán đơn vị". */
    ReportQualityUnitDto currentUnit();

    /** Id của đơn vị đó và mọi đơn vị con đến cấp Kho — phạm vi dữ liệu khi tìm kiếm. */
    List<Long> descendantIds(Long orgUnitId);

    /** Đơn vị cấp trên trực tiếp; rỗng nếu là nút gốc. */
    Optional<ReportQualityUnitDto> parentUnit(Long orgUnitId);

    /** Trả đơn vị nếu nằm trong phạm vi của người dùng, ngược lại ném lỗi "không có quyền". */
    ReportQualityUnitDto requireInScope(Long orgUnitId);

    /** Một đơn vị đang hoạt động theo id. */
    Optional<ReportQualityUnitDto> findUnit(Long orgUnitId);

    /** Đơn vị đó và mọi đơn vị con đến cấp Kho, sắp từ gốc xuống. */
    List<ReportQualityUnitDto> descendants(Long orgUnitId);

    /** Đơn vị đó rồi các đơn vị cha lên tới gốc, gần nhất đứng trước. */
    List<ReportQualityUnitDto> ancestors(Long orgUnitId);

    /** Các đơn vị con trực tiếp từ cấp Cục đến Kho. */
    List<ReportQualityUnitDto> directChildren(Long orgUnitId);

    /** Khóa dòng của đơn vị cho tới hết giao dịch, để hai lần lập đồng thời của cùng đơn vị chờ nhau. */
    void lockUnit(Long orgUnitId);
}
