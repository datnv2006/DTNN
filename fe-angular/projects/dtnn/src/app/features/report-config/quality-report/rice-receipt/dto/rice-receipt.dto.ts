import { PageResponse } from '../../../shared/dto/report-shared.dto';
import { REPORT_SOURCE, UNIT_LEVELS } from '../constants/rice-receipt.const';

/**
 * Kiểu dữ liệu của màn Báo cáo chất lượng gạo nhập kho; khớp các DTO `QualityReport*` của `report-service`.
 */

export type UnitLevel = (typeof UNIT_LEVELS)[number];

export type ReportSource = (typeof REPORT_SOURCE)[keyof typeof REPORT_SOURCE];

/** Mã lỗi nhập liệu theo spec: E-01 thiếu kỳ / năm · E-02 chưa chọn Đợt nhập. */
export type CriteriaError = 'E01' | 'E02';

/**
 * `search` = nút Tìm kiếm (Đợt nhập được để Tất cả); `report` = Xem báo cáo / Xuất excel / Lập báo cáo
 * (bắt buộc chọn mã Đợt nhập đang hiệu lực trong danh mục DOTNHAP).
 */
export type CriteriaMode = 'search' | 'report';

/** Ba cách mở khung xem biểu mẫu: xem thử theo điều kiện đang nhập, màn hình lập, hoặc bản đã lưu. */
export type ViewerMode = 'preview' | 'create' | 'detail';

/** Một đơn vị backend trả về (`QualityReportUnitDto`), đọc từ sơ đồ tổ chức `SYNC_ORG_UNIT`. */
export interface QualityReportUnit {
  id: number;
  code: string;
  name: string;
  level: UnitLevel;
  parentId: number | null;
}

/** Một lựa chọn của ô Đơn vị; `depth` là số cấp tính từ đơn vị của người dùng, để thụt lề. */
export interface UnitOption {
  value: number;
  label: string;
  code: string;
  name: string;
  level: UnitLevel;
  depth: number;
}

/** Điều kiện người dùng đang nhập ở bộ lọc hoặc popup Lập báo cáo. */
export interface ReportCriteria {
  orgId: number | null;
  orgLevel: UnitLevel | null;
  /** `null` chỉ dùng cho lần tải danh sách đầu tiên (không lọc theo năm). */
  year: number | null;
  /** Mã danh mục Đợt nhập; `null` = Tất cả (chỉ hợp lệ khi tìm kiếm). */
  batch: string | null;
  approvalStatus: string | null;
}

/** Một dòng của Danh sách báo cáo đã lập (`QualityReportRowDto`). */
export interface QualityReportRow {
  reportInstanceId: number;
  reportCode: string | null;
  reportConfigCode: string;
  reportConfigName: string | null;
  orgId: number;
  orgCode: string | null;
  orgName: string | null;
  periodType: string | null;
  year: number | null;
  /** Mã Đợt nhập đã chọn lúc lập; bản lập trước khi có Đợt nhập thì `null`. */
  batch: string | null;
  /** Lý do từ chối / hủy; chỉ có ở bản Từ chối hoặc Hủy. */
  reason?: string | null;
  performerName: string | null;
  /** Backend đã trả sẵn dạng `dd/MM/yyyy HH:mm:ss`. */
  performedAt: string | null;
  performerPosition: string | null;
  approvalStatus: string;
  canSubmit?: boolean;
  canApprove?: boolean;
  canReject?: boolean;
  canCancel?: boolean;
  canDelete?: boolean;
}

export type QualityReportPageResponse = PageResponse<QualityReportRow>;

/** Kết quả `POST /quality-report/check-create`. */
export interface CreateCheckResult {
  expectedCode: string | null;
  source: ReportSource;
}

/** Trạng thái của khung xem biểu mẫu đang mở. */
export interface ViewerState {
  mode: ViewerMode;
  /** Blob URL của file PDF đang hiển thị; facade thu hồi khi đóng. */
  url: string;
  /** Tên file khi bấm Xuất PDF. */
  fileName: string;
  /** Điều kiện đã dùng để dựng biểu mẫu (chế độ `preview` và `create`). */
  criteria?: ReportCriteria;
  /** Bản đã lưu đang xem (chế độ `detail`). */
  row?: QualityReportRow;
  /** Mã dự kiến của bản đang lập (chế độ `create`), hiện ở tiêu đề khung xem; bản đã lưu dùng `row.reportCode`. */
  reportCode?: string | null;
}
