import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable } from 'rxjs';
import type {
  MinistryDirection,
  MinistryOption,
  MinistryParams,
  MinistryWarehouseOption,
} from './ministry-catalog.dto';
import { codeName } from './ministry-options';

/** Một nút danh mục của `ministry-quality-check-catalog` (label = tên, code = mã). */
interface QualityOption {
  value: number;
  label: string;
  code: string | null;
}

const fromQuality = (rows: QualityOption[]): MinistryOption[] =>
  rows.map((r) => ({ id: r.value, code: r.code ?? '', name: r.label, label: codeName(r.code, r.label), uom: null }));

/**
 * Danh mục cho 2 màn Bộ/Ngành. Các hàm nhận `ministryCode = null` (bộ lọc chọn `Tất cả`) lấy
 * toàn bộ danh mục DTQG qua catalog chung với Quản lý chất lượng Bộ/Ngành — catalog riêng của
 * 2 màn này chỉ trả khi có Bộ cụ thể.
 */
@Injectable({ providedIn: 'root' })
export class MinistryCatalogService {
  private readonly http = inject(AppHttpApiService);

  private context(requestId: string): HttpContext {
    return new HttpContext().set(HttpApiService.REQUEST_ID, requestId).set(SKIP_GLOBAL_LOADING, true);
  }

  getMinistries(): Observable<MinistryOption[]> {
    return this.http.get<MinistryOption[]>(null, apiDtnn.ministryCatalog.ministries, {
      context: this.context('MINISTRY_CATALOG_MINISTRIES'),
    });
  }

  getMethods(direction: MinistryDirection): Observable<MinistryOption[]> {
    return this.http.get<MinistryOption[]>(null, apiDtnn.ministryCatalog.methods, {
      context: this.context('MINISTRY_CATALOG_METHODS'),
      params: { direction },
    });
  }

  getCategories(ministryCode: string | null): Observable<MinistryOption[]> {
    if (!ministryCode) {
      return this.http
        .get<QualityOption[]>(null, apiDtnn.ministryQualityCheck.goodsCategories, {
          context: this.context('MINISTRY_CATALOG_ALL_CATEGORIES'),
        })
        .pipe(map(fromQuality));
    }
    return this.http.get<MinistryOption[]>(null, apiDtnn.ministryCatalog.categories, {
      context: this.context('MINISTRY_CATALOG_CATEGORIES'),
      params: { ministryCode },
    });
  }

  /**
   * Tên hàng của một Danh mục. `categoryId = null` (chỉ ở bộ lọc, `Tất cả`) → mọi tên hàng của các
   * danh mục thuộc `ministryCode` (hoặc của mọi Bộ DTQG khi cũng `null`); khi đó không có ĐVT.
   */
  getGoods(categoryId: number | null, ministryCode: string | null = null): Observable<MinistryOption[]> {
    if (categoryId !== null) {
      return this.http.get<MinistryOption[]>(null, apiDtnn.ministryCatalog.goods, {
        context: this.context('MINISTRY_CATALOG_GOODS'),
        params: { categoryId: String(categoryId) },
      });
    }
    return this.http
      .get<QualityOption[]>(null, apiDtnn.ministryQualityCheck.goods, {
        context: this.context('MINISTRY_CATALOG_ALL_GOODS'),
        ...(ministryCode ? { params: { ministryCode } } : {}),
      })
      .pipe(map(fromQuality));
  }

  getWarehouses(ministryCode: string | null): Observable<MinistryWarehouseOption[]> {
    if (!ministryCode) {
      return this.http.get<MinistryWarehouseOption[]>(null, apiDtnn.ministryQualityCheck.warehouses, {
        context: this.context('MINISTRY_CATALOG_ALL_WAREHOUSES'),
      });
    }
    return this.http.get<MinistryWarehouseOption[]>(null, apiDtnn.ministryCatalog.warehouses, {
      context: this.context('MINISTRY_CATALOG_WAREHOUSES'),
      params: { ministryCode },
    });
  }

  getParams(): Observable<MinistryParams> {
    return this.http.get<MinistryParams>(null, apiDtnn.ministryCatalog.params, {
      context: this.context('MINISTRY_CATALOG_PARAMS'),
    });
  }
}
