import { PageableParams, PageResponse, ReportDialogMode } from '../../shared/dto/report-shared.dto';

/** Mirror `ReportConnectionDto` của backend. `password` chỉ đi CHIỀU LÊN — API không bao giờ trả về. */
export interface ReportConnection {
  reportConnectionId: number;
  code: string;
  name: string;
  url: string;
  driver: string;
  username?: string | null;
  /** Luôn `null` khi đọc; điền khi tạo/sửa để đổi mật khẩu. */
  password?: string | null;
  properties?: string | null;
  description?: string | null;
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

export interface ConnectionSearchCriteria {
  code?: string | null;
  name?: string | null;
  url?: string | null;
  username?: string | null;
  driver?: string | null;
  status?: number | null;
}

export type ConnectionSearchParams = ConnectionSearchCriteria & PageableParams;

/** Body gửi lên khi tạo / sửa / kiểm tra kết nối. */
export interface ConnectionRequest {
  reportConnectionId?: number;
  code: string;
  name: string;
  url: string;
  driver: string;
  username?: string;
  /** Để trống khi SỬA = giữ nguyên mật khẩu cũ. */
  password?: string;
  properties?: string;
  description?: string;
  status: number;
}

export type ConnectionPageResponse = PageResponse<ReportConnection>;

export interface ConnectionFormDialogData {
  mode: ReportDialogMode;
  editData?: ReportConnection;
}
