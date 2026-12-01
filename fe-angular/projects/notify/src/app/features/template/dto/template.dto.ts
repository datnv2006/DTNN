/** Khớp `NtfTemplateDto` của backend (notify-service). Không thêm/bớt field ở đây. */
export interface NtfTemplate {
  id: number;
  orgUnitCode: string;
  moduleCode: string;
  channelCode: string;
  eventCode: string;
  /** SMS → `ITG_ENDPOINT.CODE`; EMAIL/WEB/MOBILE để trống. */
  senderCode: string | null;
  titleTemplate: string | null;
  bodyTemplate: string | null;
  /** FreeMarker, tối đa 1000 ký tự — đường dẫn mở màn nghiệp vụ khi bấm thông báo. */
  linkTemplate: string | null;
  contentType: string | null;
  retryNumber: number | null;
  /** Khoảng CỐ ĐỊNH (giây) giữa 2 lần gửi lại tự động; NULL = 60. */
  retryIntervalSec: number | null;
  /** JSON biến mẫu, dùng cho preview. */
  sampleVariables: string | null;
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Bộ lọc — khớp `NtfTemplateFilterRequest`. */
export interface TemplateSearchCriteria {
  keyword?: string;
  orgUnitCode?: string;
  moduleCode?: string;
  channelCode?: string;
  eventCode?: string;
  status?: number;
}

export interface TemplateSearchParams extends TemplateSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface TemplatePageResponse {
  content: NtfTemplate[];
  pageNumber: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
  numberOfElements: number;
}

/** Xem trước — khớp `TemplatePreviewRequest`/`TemplatePreviewResponse`. */
export interface TemplatePreviewRequest {
  templateId?: number | null;
  titleTemplate?: string | null;
  bodyTemplate?: string | null;
  linkTemplate?: string | null;
  /** Chính sách link theo kênh — gửi kênh đang chọn trong form. */
  channelCode?: string | null;
  variables?: Record<string, unknown> | null;
}

export interface TemplatePreviewResponse {
  title: string | null;
  body: string | null;
  /** Link đã render; null khi template không khai `linkTemplate`. */
  renderedLink: string | null;
  /** Lý do link sẽ bị bỏ (lỗi render / sai định dạng theo kênh); null = hợp lệ. Không che title/body. */
  linkError: string | null;
  contentType: string | null;
  /**
   * Lỗi cú pháp FreeMarker. Backend CỐ Ý không trả lỗi HTTP cho việc này — người dùng gõ dở là
   * chuyện thường, màn hình chỉ hiện dòng lỗi nhẹ chứ không đỏ toàn trang.
   */
  error: string | null;
}

/** 4 mode của dialog — khuôn giống `ap-domain` của dtnn. */
export type TemplateDialogMode = 'add' | 'edit' | 'copy' | 'view';

export interface TemplateDialogResult {
  record?: NtfTemplate;
  /**
   * Mode lúc BẤM LƯU, không phải mode lúc mở. Mở ở `view` rồi bấm Sửa thì `savedMode='edit'` —
   * facade bám field này để chọn thông báo, đừng bám mode lúc mở.
   */
  savedMode?: TemplateDialogMode;
  deleteRequested?: boolean;
}

/** 1 dòng `AP_DOMAIN` dùng để đổ dropdown. */
export interface ApDomainOption {
  code: string;
  name: string;
  value?: string | null;
}

/**
 * Dữ liệu facade truyền vào dialog qua `DynamicDialogConfig.data`.
 *
 * 4 danh mục mã đi kèm ở đây thay vì để dialog tự gọi API: màn list đã nạp một lần khi vào màn
 * (`TemplateFacade.loadApDomains`), mở dialog gọi lại 4 lượt nữa là 4 request vô ích mỗi lần bấm
 * Thêm/Sửa.
 */
export interface TemplateFormDialogData {
  mode: TemplateDialogMode;
  editData?: NtfTemplate;
  orgUnits: ApDomainOption[];
  modules: ApDomainOption[];
  channels: ApDomainOption[];
  smsEndpoints: ApDomainOption[];
}
