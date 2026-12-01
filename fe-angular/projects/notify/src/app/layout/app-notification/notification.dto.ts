export interface InboxNotification {
  id: string;
  eventCode: string;
  title: string | null;
  body: string | null;
  contentType: string | null;
  correlationId: string | null;
  /** Đường dẫn tương đối mở màn nghiệp vụ (từ gốc domain); null = không có link. */
  link: string | null;
  createdAt: string;
  readAt: string | null;
}

export interface InboxPage {
  content: InboxNotification[];
  pageNumber: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
  numberOfElements: number;
}

export interface InboxSearchRequest {
  filter: Record<string, never>;
  pagination: {
    page: number;
    size: number;
  };
  sorts: never[];
}

export interface UnreadCountResponse {
  unreadCount: number;
}
