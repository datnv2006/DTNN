import { HttpContext } from '@angular/common/http';
import { HttpApiService } from '@cdtnn-core/common';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { MINISTRY_DEFAULT_SORTS } from './ministry.const';
import type { MinistryAttachment, MinistryFileRef, MinistryFilter } from './ministry.dto';

/** Tệp đính kèm như BE trả (`files[]` của cả Nhập lẫn Xuất). */
export interface BackendFile {
  documentId: number;
  fileId?: number | null;
  fileName?: string | null;
  fileSize?: number | null;
  content?: string | null;
}

export const toAttachments = (files: BackendFile[] | null | undefined): MinistryAttachment[] =>
  (files ?? []).map((f) => ({
    documentId: f.documentId,
    fileId: f.fileId ?? null,
    fileName: f.fileName ?? '',
    fileSize: f.fileSize ?? null,
    content: f.content ?? null,
  }));

/** Hợp đồng BE: `files: [{ documentId, content }]` thay cho `documentIds`. */
export const toBackendFiles = (files: MinistryFileRef[]): MinistryFileRef[] =>
  files.map((f) => ({ documentId: f.documentId, content: f.content }));

export const searchBody = <F>(filter: F, page: number, size: number) => ({
  filter,
  pagination: { page, size },
  sorts: MINISTRY_DEFAULT_SORTS,
});

export const keywordOf = (filter: MinistryFilter): string | null => filter.keyword.trim() || null;

/** `HttpContext` của một lời gọi; `silent` = không bật BlockUI (dữ liệu nền như danh mục). */
export const requestContext = (requestId: string, silent = false): HttpContext => {
  const ctx = new HttpContext().set(HttpApiService.REQUEST_ID, requestId);
  return silent ? ctx.set(SKIP_GLOBAL_LOADING, true) : ctx;
};
