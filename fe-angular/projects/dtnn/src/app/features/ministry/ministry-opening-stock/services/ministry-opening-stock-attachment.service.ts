import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { forkJoin, map, type Observable, of, switchMap } from 'rxjs';
import {
  MINISTRY_OPENING_STOCK_LINK_ROLE,
  MINISTRY_OPENING_STOCK_OBJECT_TYPE,
  MINISTRY_OPENING_STOCK_REQUEST_ID as REQUEST_ID,
} from '../constants/ministry-opening-stock.const';
import type { OpeningStockAttachmentRow, OpeningStockDocumentRow } from '../dto/ministry-opening-stock.dto';

const ctx = (requestId: string) => new HttpContext().set(HttpApiService.REQUEST_ID, requestId);

const toAttachmentRow = (row: OpeningStockDocumentRow, index: number): OpeningStockAttachmentRow => {
  const file = (row.files ?? [])[0];
  return {
    key: `ATT-${row.documentId ?? index}`,
    documentId: row.documentId ?? null,
    fileId: file?.fileId ?? null,
    description: row.description ?? row.documentName ?? '',
    fileName: file?.fileName ?? '',
    file: null,
  };
};

/**
 * File đính kèm của Tồn kho ban đầu — hạ tầng DOCUMENT / DOCUMENT_FILE / DOCUMENT_LINK của inventory-service
 * (`DocumentController`), OBJECT_TYPE `OPENING_STOCK`. Cùng cách màn Yêu cầu chất lượng đang làm.
 */
@Injectable({ providedIn: 'root' })
export class MinistryOpeningStockAttachmentService {
  private readonly http = inject(AppHttpApiService);

  /** Các dòng đính kèm đã lưu của một bản ghi. */
  attachments(openingStockId: number): Observable<OpeningStockAttachmentRow[]> {
    return this.http
      .get<OpeningStockDocumentRow[]>(null, apiDtnn.qualityDocument.byObject, {
        context: ctx(REQUEST_ID.ATTACHMENTS),
        objectType: MINISTRY_OPENING_STOCK_OBJECT_TYPE,
        objectId: openingStockId,
        role: MINISTRY_OPENING_STOCK_LINK_ROLE,
      })
      .pipe(map((rows) => (rows ?? []).map(toAttachmentRow)));
  }

  /**
   * Đồng bộ đính kèm SAU khi bản ghi đã có id (BE không nhận file kèm bản ghi trong 1 nhịp): dòng mới thì upload +
   * link, dòng bị bỏ thì xóa document. Chỉ xử lý phần chênh lệch.
   */
  sync(openingStockId: number, rows: OpeningStockAttachmentRow[], removedDocumentIds: number[]): Observable<unknown> {
    const calls: Observable<unknown>[] = [
      ...removedDocumentIds.map((id) =>
        this.http.delete<void>(null, apiDtnn.qualityDocument.delete, {
          context: ctx(REQUEST_ID.DELETE_ATTACHMENT),
          id,
        }),
      ),
      ...rows
        .filter((row) => !row.documentId && (row.file || row.description.trim()))
        .map((row) => this.upload(openingStockId, row)),
    ];
    return calls.length ? forkJoin(calls) : of(null);
  }

  private upload(openingStockId: number, row: OpeningStockAttachmentRow): Observable<unknown> {
    const description = row.description.trim();
    const formData = new FormData();
    // Phần `document` là JSON nên phải là Blob có content-type để @RequestPart bind sang DocumentReq.
    formData.append(
      'document',
      new Blob(
        [
          JSON.stringify({
            // `documentName` là @NotBlank phía BE — dòng chỉ có tệp thì lấy tên tệp.
            documentName: description || row.fileName || 'Tài liệu đính kèm',
            documentType: MINISTRY_OPENING_STOCK_OBJECT_TYPE,
            description: description || null,
            status: 1,
          }),
        ],
        { type: 'application/json' },
      ),
    );
    if (row.file) {
      formData.append('files', row.file, row.file.name);
    }
    return this.http
      .post<OpeningStockDocumentRow, FormData>(null, formData, apiDtnn.qualityDocument.upload, {
        context: ctx(REQUEST_ID.UPLOAD_ATTACHMENT),
      })
      .pipe(
        switchMap((doc) =>
          this.http.post<void, { objectType: string; objectId: number; linkRole: string }>(
            null,
            {
              objectType: MINISTRY_OPENING_STOCK_OBJECT_TYPE,
              objectId: openingStockId,
              linkRole: MINISTRY_OPENING_STOCK_LINK_ROLE,
            },
            apiDtnn.qualityDocument.link,
            { context: ctx(REQUEST_ID.UPLOAD_ATTACHMENT), id: doc?.documentId },
          ),
        ),
      );
  }
}
