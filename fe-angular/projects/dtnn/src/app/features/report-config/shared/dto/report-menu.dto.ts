/**
 * Một node trên cây menu báo cáo — khớp `ReportMenuNodeDto` của `report-service`
 * (`GET /report-functions/menu`).
 *
 * Cây này BE đã lọc theo quyền của người gọi, FE không lọc lại.
 */
export interface ReportMenuNode {
  /** `GROUP` = nhóm báo cáo (có `children`); `REPORT` = lá, mở `/report/viewer/{code}`. */
  type: 'GROUP' | 'REPORT';

  /** Mã nhóm (GROUP) hoặc mã báo cáo (REPORT). Với REPORT đây cũng là mã chức năng phân quyền. */
  code: string;

  name: string;

  /** BE bỏ hẳn trường này ở node REPORT (`@JsonInclude(NON_NULL)`), nên phải để optional. */
  children?: ReportMenuNode[];
}
