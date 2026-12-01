/** Bảng gốc của một thẻ việc — cùng giá trị `DOC_SIGNATURE.OWNER_TABLE`. */
export type MyWorkOwnerTable = 'DOC_HEADER' | 'REPORT_INSTANCE';

/** Một thẻ việc — `MyWorkItemDto` của config-engine-service. */
export interface MyWorkItem {
  ownerTable: MyWorkOwnerTable;
  ownerId: number;
  /** Số chứng từ / mã bản báo cáo. */
  code?: string | null;
  /** Tên loại chứng từ / tên báo cáo. */
  typeName?: string | null;
  /** Chứng từ: mã loại chứng từ — vào `?docCode=` của link (thiếu thì màn chứng từ không biết mở form nào). */
  docTypeCode?: string | null;
  /** Chứng từ: IMPORT / EXPORT / NONE. */
  direction?: string | null;
  /** Báo cáo: mã cấu hình — đoạn `:code` của `/report/viewer/:code`. */
  reportConfigCode?: string | null;
  /** Bước đang chờ (chỉ nhóm chờ duyệt). */
  stepName?: string | null;
  orgName?: string | null;
  creatorName?: string | null;
  approvalStatus?: string | null;
  /** ISO local datetime — lúc được giao (chờ duyệt) / lúc ký (đã thực hiện). */
  actionAt?: string | null;
  dueDate?: string | null;
  dueSoon?: boolean;
  /** Đã thực hiện: SIGNED / REJECTED. */
  signResult?: 'SIGNED' | 'REJECTED' | null;
}

/** `MyWorkDto` của config-engine-service. */
export interface MyWorkSummary {
  fullName?: string | null;
  positionName?: string | null;
  orgUnitName?: string | null;
  /** bpm-service không trả lời — nhóm chờ duyệt rỗng vì không tải được, không phải vì hết việc. */
  pendingUnavailable?: boolean;
  pendingCount: number;
  dueSoonCount: number;
  dueSoonHours: number;
  doneCount: number;
  doneDays: number;
  pending: MyWorkItem[];
  done: MyWorkItem[];
}

/** Đề nghị gia hạn thực hiện của Quyết định xuất — `DocExtensionRequestDto` của config-engine-service. */
export interface ExtensionRequest {
  docExtensionRequestId: number;
  /** Quyết định xuất được đề nghị gia hạn. */
  docHeaderId: number;
  docNo?: string | null;
  docTypeCode?: string | null;
  direction?: string | null;
  /** Đơn vị đề nghị. */
  orgName?: string | null;
  /** Gửi đến. */
  recipientName?: string | null;
  /** ISO local datetime — ngày gửi. */
  createdAt?: string | null;
  /** ISO yyyy-MM-dd — hạn đề xuất. */
  proposedDate?: string | null;
  reason: string;
  requestStatus: 'PENDING' | 'APPROVED' | 'REJECTED';
  /** ISO yyyy-MM-dd — hạn hiệu lực hiện tại. */
  currentDeadline?: string | null;
  approvedEndDate?: string | null;
  decisionComment?: string | null;
}

/** Quyết định của người phê duyệt: duyệt cần `approvedEndDate`, từ chối cần `comment`. */
export interface ExtensionDecision {
  approvedEndDate: string | null;
  comment: string | null;
}

/** Tab lọc của màn — `all` hiện cả 2 nhóm. */
export type MyWorkFilter = 'all' | 'pending' | 'done';
