import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { AppHttpApiService } from '@core/http-api.service';
import { HttpApiService } from '@cdtnn-core/common';
import { Observable } from 'rxjs';
import { DOSSIER_TYPE_REQUEST_ID } from '../constants/dossier-type.const'; 
import { DossierType, DossierTypePageResponse, DossierTypeRequest, DossierTypeSearchParams } from '../dto/dossier-type.dto';
import { apiDtnn } from '../../../../core/api.dtnn.const';

@Injectable({
  providedIn: 'root',
})
export class DossierTypeService {
  private readonly http = inject(AppHttpApiService);

 search(params: DossierTypeSearchParams): Observable<DossierTypePageResponse> {
  const body = {
    filter: {
      ...(params.code ? { code: params.code } : {}),
      ...(params.name ? { name: params.name } : {}),
      ...(params.processCode ? { processCode: params.processCode } : {}),
      ...(params.status !== null && params.status !== undefined
        ? { status: params.status }
        : {}),
    },
    pagination: {
      page: params.page,
      size: params.pageSize,
    },
    sorts: [
      {
        field: 'dossierTypeId',
        direction: (params.sortDirection || 'DESC').toUpperCase(),
      },
    ],
  };

  return this.http.post<DossierTypePageResponse, typeof body>(
    null,
    body,
    apiDtnn.dossierType.search,
    {
      context: new HttpContext().set(
        HttpApiService.REQUEST_ID,
        DOSSIER_TYPE_REQUEST_ID.SEARCH
      ),
    }
  );
}

  create(data: DossierTypeRequest): Observable<DossierType> {
    return this.http.post<DossierType, DossierTypeRequest>(null, data, apiDtnn.dossierType.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOSSIER_TYPE_REQUEST_ID.CREATE),
    });
  }

  update(data: DossierTypeRequest): Observable<DossierType> {
    return this.http.put<DossierType, DossierTypeRequest>(null, data, apiDtnn.dossierType.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOSSIER_TYPE_REQUEST_ID.UPDATE),
    });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.dossierType.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOSSIER_TYPE_REQUEST_ID.DELETE),
      id,
    });
  }
}
