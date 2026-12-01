import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable } from 'rxjs';

interface UploadedDocument {
  documentId?: number | null;
  files?: { fileId?: number | null; fileName?: string | null }[] | null;
}

const REQUEST_ID = { UPLOAD: 'MINISTRY_DOCUMENT_UPLOAD', DOWNLOAD: 'MINISTRY_DOCUMENT_DOWNLOAD' } as const;

/** Tải / tải về tệp đính kèm — dùng chung cho Nhập và Xuất (chỉ khác `documentType`). */
@Injectable({ providedIn: 'root' })
export class MinistryDocumentService {
  private readonly http = inject(AppHttpApiService);

  /** Lỗi tải lên (kể cả BE không lưu được tệp) đi qua toast của interceptor. */
  upload(file: File, documentType: string): Observable<{ documentId: number }> {
    const form = new FormData();
    form.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name.slice(0, 255), documentType, status: 1 })], {
        type: 'application/json',
      }),
    );
    form.append('files', file, file.name);
    return this.http
      .post<UploadedDocument, FormData>(null, form, apiDtnn.qualityDocument.upload, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.UPLOAD),
      })
      .pipe(
        map((doc) => {
          if (doc?.documentId == null || doc.files?.[0]?.fileId == null) {
            throw new Error('MINISTRY_DOCUMENT_NOT_STORED');
          }
          return { documentId: doc.documentId };
        }),
      );
  }

  download(fileId: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.qualityDocument.download, {
      fileId,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.DOWNLOAD).set(SKIP_GLOBAL_LOADING, true),
      responseType: 'blob' as 'json',
    });
  }
}
