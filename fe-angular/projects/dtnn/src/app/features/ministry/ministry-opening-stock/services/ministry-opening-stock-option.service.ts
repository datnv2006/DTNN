import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable, shareReplay } from 'rxjs';
import {
  MINISTRY_OPENING_STOCK_MINISTRY_ORDER,
  MINISTRY_OPENING_STOCK_REQUEST_ID as REQUEST_ID,
} from '../constants/ministry-opening-stock.const';
import type { OpeningStockOption, OpeningStockWarehouseNode } from '../dto/ministry-opening-stock.dto';
import { toCodeNameLabel, toMinistryOptions } from '../utils/ministry-opening-stock.util';

/** Phần tử BE trả cho combobox (`QualityOptionDto`): khóa, tên, mã. */
interface OpeningStockApiOption {
  value?: number | null;
  label?: string | null;
  code?: string | null;
  /** Đơn vị tính — chỉ API Tên hàng trả. */
  uom?: string | null;
  uomName?: string | null;
}

/** `QualityOptionDto` → option `Mã — Tên`; bỏ dòng thiếu khóa. */
const toCodeNameOptions = (rows: OpeningStockApiOption[] | null | undefined): OpeningStockOption[] =>
  (rows ?? []).flatMap((row) => {
    if (row.value == null) {
      return [];
    }
    const code = row.code?.trim() || undefined;
    return [{ value: row.value, label: toCodeNameLabel(code, row.label), code, uom: row.uom?.trim() || undefined, uomName: row.uomName?.trim() || undefined }];
  });

/** Thứ tự theo `MINISTRY_OPENING_STOCK_MINISTRY_ORDER`; Bộ ngoài danh sách đó xếp sau, theo mã. */
const ministryRank = (option: OpeningStockOption): number => {
  const index = MINISTRY_OPENING_STOCK_MINISTRY_ORDER.indexOf((option.code ?? '').trim().toUpperCase());
  return index < 0 ? MINISTRY_OPENING_STOCK_MINISTRY_ORDER.length : index;
};

const compareMinistryOptions = (x: OpeningStockOption, y: OpeningStockOption): number =>
  ministryRank(x) - ministryRank(y) || (x.code ?? '').localeCompare(y.code ?? '');

/** Nguồn các combobox của màn Tồn kho ban đầu: Bộ/Ngành, Danh mục hàng DTQG, Tên hàng, cây Kho dự trữ. */
@Injectable({ providedIn: 'root' })
export class MinistryOpeningStockOptionService {
  private readonly http = inject(AppHttpApiService);

  private warehouseTree$?: Observable<OpeningStockWarehouseNode[]>;

  /**
   * Mọi Bộ/Ngành (nút gốc) kèm cây kho của từng Bộ — `GET /inventory/api/opening-stock/ministries`, cache cả phiên.
   *
   * KHÔNG dùng `category-service /warehouse/tree`: cây đó bị cắt theo phân quyền dữ liệu kho (người dùng chỉ được cấp
   * BCA, BCT thì chỉ thấy 2 Bộ), trong khi lưới danh sách trả bản ghi của mọi Bộ.
   */
  warehouseTree(): Observable<OpeningStockWarehouseNode[]> {
    if (!this.warehouseTree$) {
      this.warehouseTree$ = this.http
        .get<OpeningStockWarehouseNode[]>(null, apiDtnn.ministryOpeningStock.ministries, {
          context: new HttpContext()
            .set(HttpApiService.REQUEST_ID, REQUEST_ID.WAREHOUSE_TREE)
            .set(SKIP_GLOBAL_LOADING, true),
        })
        .pipe(
          map((roots) => roots ?? []),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.warehouseTree$;
  }

  /** Bộ/Ngành = nút gốc, sắp theo thứ tự màn mẫu (`MINISTRY_OPENING_STOCK_MINISTRY_ORDER`), còn lại theo mã. */
  ministries(): Observable<OpeningStockOption[]> {
    return this.warehouseTree().pipe(map((roots) => toMinistryOptions(roots).sort(compareMinistryOptions)));
  }

  /**
   * Danh mục hàng DTQG của Bộ `ministryId` (bỏ trống ⇒ mọi danh mục có Bộ quản lý) — `GET /opening-stock/goods-categories`,
   * lọc qua GOODS_CATEGORY_MINISTRY đúng như kiểm tra khi Lưu. Backend trả `{ value: id, label: tên, code: mã }`.
   *
   * @param includeUsed `true` ở ô lọc của danh sách; cả form Thêm/Sửa cũng dùng `true` — backend chấp nhận danh mục được Bộ quản lý HOẶC đã có tồn kho trong Bộ.
   */
  goodsCategories(ministryId?: number | null, includeUsed = false): Observable<OpeningStockOption[]> {
    return this.http
      .get<OpeningStockApiOption[]>(null, apiDtnn.ministryOpeningStock.goodsCategories, {
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS_CATEGORIES)
          .set(SKIP_GLOBAL_LOADING, true),
        params: {
          ...(ministryId != null ? { ministryId: String(ministryId) } : {}),
          // Ô LỌC ở danh sách: gộp cả danh mục của bản ghi tồn kho đã có để dropdown khớp bảng.
          ...(includeUsed ? { includeUsed: 'true' } : {}),
        },
      })
      .pipe(map(toCodeNameOptions));
  }

  /**
   * Tên hàng (mọi cấp, đang hoạt động) — `GET /opening-stock/goods`, ánh xạ theo cả Bộ và Danh mục: có `goodsCategoryId` ⇒
   * hàng của danh mục đó; `null` ⇒ hàng của mọi danh mục thuộc Bộ `ministryId` (cùng tập với ô Danh mục).
   *
   * @param includeUsed `true` ở ô lọc của danh sách (gộp cả danh mục đã có tồn kho); form Thêm/Sửa cũng dùng `true`.
   */
  goods(
    goodsCategoryId: number | null,
    ministryId?: number | null,
    includeUsed = false,
  ): Observable<OpeningStockOption[]> {
    return this.http
      .get<OpeningStockApiOption[]>(null, apiDtnn.ministryOpeningStock.goods, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS).set(SKIP_GLOBAL_LOADING, true),
        params: {
          ...(goodsCategoryId != null ? { goodsCategoryId: String(goodsCategoryId) } : {}),
          ...(ministryId != null ? { ministryId: String(ministryId) } : {}),
          ...(includeUsed ? { includeUsed: 'true' } : {}),
        },
      })
      .pipe(map(toCodeNameOptions));
  }

  /**
   * Kho dự trữ (phẳng, mọi cấp, kể cả nút gốc) của Bộ `ministryId` — `GET /opening-stock/warehouses`. Không chọn
   * danh mục / hàng ⇒ mọi kho của Bộ; có chọn ⇒ chỉ kho đã có tồn kho của hàng / danh mục đó. Dùng cho ô LỌC ở danh sách;
   * form Thêm/Sửa dùng ô chọn cây dựng từ `warehouseTree()`.
   */
  warehouses(
    ministryId: number | null,
    goodsCategoryId: number | null,
    goodsId: number | null,
  ): Observable<OpeningStockOption[]> {
    return this.http
      .get<OpeningStockApiOption[]>(null, apiDtnn.ministryOpeningStock.warehouses, {
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, REQUEST_ID.WAREHOUSES)
          .set(SKIP_GLOBAL_LOADING, true),
        params: {
          ...(ministryId != null ? { ministryId: String(ministryId) } : {}),
          ...(goodsCategoryId != null ? { goodsCategoryId: String(goodsCategoryId) } : {}),
          ...(goodsId != null ? { goodsId: String(goodsId) } : {}),
        },
      })
      .pipe(map(toCodeNameOptions));
  }
}
