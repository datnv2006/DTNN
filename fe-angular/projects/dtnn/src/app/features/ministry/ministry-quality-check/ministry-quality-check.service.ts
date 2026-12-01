import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { type Observable } from 'rxjs';
import type {
  MinistryQualityCheckDto,
  MinistryQualityCheckFilter,
  MinistryQualityCheckPageResponse,
  MinistryGoodsCategoryOption,
  MinistryGoodsOption,
  MinistryWarehouseOption,
} from './ministry-quality-check.dto';

@Injectable({ providedIn: 'root' })
export class MinistryQualityCheckService {
  private readonly http = inject(AppHttpApiService);

  search(
    filter: MinistryQualityCheckFilter,
    pageIndex: number,
    pageSize: number,
  ): Observable<MinistryQualityCheckPageResponse> {
    const body = {
      filter: {
        ...filter,
        keyword: filter.keyword.trim() || null,
        ministryCode: filter.ministryCode.trim() || null,
        inspectionKind: filter.inspectionKind.trim() || null,
        checkDateFrom: filter.checkDateFrom || null,
        checkDateTo: filter.checkDateTo || null,
        inspectorName: filter.inspectorName.trim() || null,
        minutesNo: filter.minutesNo.trim() || null,
        checkResult: filter.checkResult.trim() || null,
        statusDesc: filter.statusDesc.trim() || null,
      },
      pagination: { page: pageIndex + 1, size: pageSize },
      sorts: [{ field: 'checkDate', direction: 'DESC' }],
    };

    return this.http.post<MinistryQualityCheckPageResponse, typeof body>(
      null,
      body,
      apiDtnn.ministryQualityCheck.search,
      {
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, 'MINISTRY_QUALITY_CHECK_SEARCH')
          .set(SKIP_GLOBAL_LOADING, true),
      },
    );
  }

  getById(id: number): Observable<MinistryQualityCheckDto> {
    return this.http.get<MinistryQualityCheckDto>(null, apiDtnn.ministryQualityCheck.byId, {
      id,
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, 'MINISTRY_QUALITY_CHECK_BY_ID')
        .set(SKIP_GLOBAL_LOADING, true),
    });
  }

  getGoodsCategories(ministryCode?: string | null): Observable<MinistryGoodsCategoryOption[]> {
    return this.http.get<MinistryGoodsCategoryOption[]>(
      null,
      apiDtnn.ministryQualityCheck.goodsCategories,
      {
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, 'MINISTRY_QUALITY_CHECK_GOODS_CATEGORIES')
          .set(SKIP_GLOBAL_LOADING, true),
        ...(ministryCode ? { params: { ministryCode } } : {}),
      },
    );
  }

  getGoods(
    goodsCategoryId?: number | null,
    ministryCode?: string | null,
  ): Observable<MinistryGoodsOption[]> {
    return this.http.get<MinistryGoodsOption[]>(null, apiDtnn.ministryQualityCheck.goods, {
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, 'MINISTRY_QUALITY_CHECK_GOODS')
        .set(SKIP_GLOBAL_LOADING, true),
      ...(goodsCategoryId != null
        ? { params: { goodsCategoryId: String(goodsCategoryId) } }
        : ministryCode
          ? { params: { ministryCode } }
          : {}),
    });
  }

  getWarehouses(ministryCode?: string | null): Observable<MinistryWarehouseOption[]> {
    return this.http.get<MinistryWarehouseOption[]>(
      null,
      apiDtnn.ministryQualityCheck.warehouses,
      {
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, 'MINISTRY_QUALITY_CHECK_WAREHOUSES')
          .set(SKIP_GLOBAL_LOADING, true),
        ...(ministryCode ? { params: { ministryCode } } : {}),
      },
    );
  }
}
