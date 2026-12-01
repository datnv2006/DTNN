import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST, SilentHttpError } from '@core/silent-error.interceptor';
import { catchError, of, switchMap, throwError, type Observable } from 'rxjs';
import type { DocType } from '../../category/doc-type/dto/doc-type.dto';
import type { DocHeaderDto } from '../../document-dynamic/dto/document-dynamic.dto';
import type { QualityPageResponse } from '../../quality/shared/dto/quality-common.dto';
import type { StockMovement, StockMovementDocument, StockMovementFilter } from './stock-movement.dto';
import { stockMovementPreview } from './stock-movement-preview';

@Injectable()
export class StockMovementService {
  private readonly http = inject(AppHttpApiService);
  private context(action: string): HttpContext {
    return new HttpContext().set(HttpApiService.REQUEST_ID, `STOCK_MOVEMENT_${action}`).set(SKIP_ERROR_TOAST, true);
  }
  search(filter: StockMovementFilter, page: number, size: number): Observable<QualityPageResponse<StockMovement>> {
    const body = { filter, pagination: { page: page + 1, size } };
    return this.http.post<QualityPageResponse<StockMovement>, typeof body>(
      null,
      body,
      apiDtnn.stockMovementLookup.search,
      {
        context: this.context('SEARCH'),
      },
    );
  }
  documents(id: number): Observable<StockMovementDocument[]> {
    return this.http.get<StockMovementDocument[]>(null, apiDtnn.stockMovementLookup.documents, {
      id,
      context: this.context('DOCUMENTS'),
    });
  }
  export(filter: StockMovementFilter): Observable<Blob> {
    return this.http.post<Blob, { filter: StockMovementFilter }>(null, { filter }, apiDtnn.stockMovementLookup.export, {
      context: this.context('EXPORT'),
      responseType: 'blob' as 'json',
    });
  }
  exportDocuments(id: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.stockMovementLookup.exportDocuments, {
      id,
      context: this.context('EXPORT_DOCUMENTS'),
      responseType: 'blob' as 'json',
    });
  }
  preview(id: number): Observable<Blob> {
    return this.http
      .get<Blob>(null, apiDtnn.importDoc.businessMinutes.renderFile, {
        id,
        params: { attachment: 'false', view: 'true' },
        context: this.context('PREVIEW'),
        responseType: 'blob' as 'json',
      })
      .pipe(
        catchError((error: unknown) => {
          const original = error instanceof SilentHttpError ? error.response : error;
          return this.http
            .get<DocHeaderDto>(null, apiDtnn.importDoc.businessMinutes.byId, {
              id,
              params: { includeDocument: 'false' },
              context: this.context('PREVIEW_DETAIL'),
            })
            .pipe(
              switchMap((header) =>
                this.http
                  .get<DocType>(
                    null,
                    apiDtnn.docType.byCode.replace('{code}', encodeURIComponent(header.docTypeCode ?? '')),
                    {
                      context: this.context('PREVIEW_CONFIG'),
                    },
                  )
                  .pipe(
                    switchMap((config) => {
                      // A configured template failing to render must remain an error, never be replaced silently.
                      if (config.templatePath?.trim() || header.approvalStatus !== 'DaDuyet' || header.status === 0) {
                        return throwError(() => original);
                      }
                      return of(stockMovementPreview(header, config));
                    }),
                  ),
              ),
              catchError((failure: unknown) =>
                throwError(() => (failure instanceof SilentHttpError ? failure.response : failure)),
              ),
            );
        }),
      );
  }
}
