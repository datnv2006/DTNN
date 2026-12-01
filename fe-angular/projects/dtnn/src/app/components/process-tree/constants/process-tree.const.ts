/** Hằng số chung của cây tiến trình: badge, mã trạng thái. */
import type {
  DocStatus,
  ExecStatus,
  ProcessTreeBadge,
  ProcessTreeDirection,
} from '../dto/process-tree.dto';

/** Mã duyệt nhiều cấp quy về "Đã duyệt" trên cây. */
export const APPROVED_STATUS_CODES: readonly string[] = [
  'DaDuyet',
  'DaDuyetLDCuc',
  'DaDuyetLD',
  'BanHanh',
  'HoanThanh',
  'DuHoSo',
];

export const DOC_STATUS_BADGE: Record<DocStatus, ProcessTreeBadge> = {
  DuThao: { labelKey: 'processTree.status.duThao', tone: 'draft' },
  ChoDuyet: { labelKey: 'processTree.status.choDuyet', tone: 'pending' },
  DaDuyet: { labelKey: 'processTree.status.daDuyet', tone: 'approved' },
  TuChoi: { labelKey: 'processTree.status.tuChoi', tone: 'rejected' },
  DaHuy: { labelKey: 'processTree.status.daHuy', tone: 'canceled' },
};

/** Cây nhập dùng lại màu trạng thái văn bản; cây xuất có bộ màu và nhãn "Đã hoàn thành" riêng. */
export const EXEC_STATUS_BADGE: Record<ProcessTreeDirection, Record<ExecStatus, ProcessTreeBadge>> = {
  import: {
    ChuaTH: { labelKey: 'processTree.exec.chuaThucHien', tone: 'canceled' },
    DangTH: { labelKey: 'processTree.exec.dangThucHien', tone: 'pending' },
    DaTH: { labelKey: 'processTree.exec.hoanThanh', tone: 'approved' },
  },
  export: {
    ChuaTH: { labelKey: 'processTree.exec.chuaThucHien', tone: 'exec-todo' },
    DangTH: { labelKey: 'processTree.exec.dangThucHien', tone: 'exec-doing' },
    DaTH: { labelKey: 'processTree.exec.daHoanThanh', tone: 'exec-done' },
  },
};

/** Tiền tố khoá sessionStorage lưu trạng thái thu/mở của cây nhập. */
export const PROCESS_TREE_STORAGE_PREFIX = 'dd-process-tree';

/**
 * Node Nhập hàng vào kho (Vật tư) không vòng đời văn bản — trạng thái BE suy theo serial đã nhập (`progressStatus`, md §4.3).
 * Nhãn lấy `progressStatusName` của BE; chữ ở đây chỉ dự phòng khi BE chưa trả tên.
 */
export const SERIAL_PROGRESS_BADGE: Record<string, ProcessTreeBadge> = {
  DangNhap: { labelKey: '', label: 'Đang nhập', tone: 'pending' },
  HoanThanh: { labelKey: '', label: 'Hoàn thành', tone: 'approved' },
  HuyTheoPhieu: { labelKey: '', label: 'Hủy theo phiếu', tone: 'canceled' },
};
