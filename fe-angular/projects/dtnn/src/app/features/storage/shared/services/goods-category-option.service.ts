import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, map, shareReplay } from 'rxjs';
import type { QualityPageResponse } from '../../../quality/shared/dto/quality-common.dto';
import type { GoodsCategoryOption } from '../dto/storage-common.dto';

/** Bản ghi thô trả về từ `POST /category/api/goods-category/search`. */
interface GoodsCategoryRow {
  id?: number | null;
  categoryCode?: string | null;
  categoryName?: string | null;
  /** Alias của `categoryName` do backend đặt thêm — phòng khi bản ghi cũ chỉ có field này. */
  goodsClassName?: string | null;
}

/** Danh mục loại hàng thường chỉ vài chục dòng; lấy một trang đủ lớn thay vì cuộn phân trang. */
const PAGE_SIZE = 200;

const REQUEST_ID = 'STORAGE_GOODS_CATEGORY';

/**
 * Nguồn ô chọn **Loại hàng** cho Lưu kho (Thẻ kho / Thẻ kiểm kê).
 *
 * Sao lại từ `import-goods/services/goods-category-option.service.ts` (đã xóa 2026-09-22 cùng
 * module chứng từ tĩnh — xem `backend/CLAUDE.md` mục "Khối chứng từ của inout-service đang RỖNG").
 * Lưu kho vẫn cần đủ `{id, categoryCode, categoryName}` (`categoryCode` để suy `StorageFlow` ở
 * `stock-card.facade.ts`) — khác `QualityOptionService.goodsCategories()` chỉ trả `{value, label}`.
 *
 * Gọi thẳng `category-service` (danh mục dùng chung — CLAUDE.md §1b) và `shareReplay` vì danh mục
 * gần như tĩnh trong một lần dùng màn. Cache sống theo route (khai ở `providers` của route).
 *
 * Chỉ lấy bản ghi `status = 1` (đang hoạt động): loại hàng đã ngừng dùng thì không được phép chọn
 * để lập thẻ mới.
 */
@Injectable()
export class GoodsCategoryOptionService {
  private readonly http = inject(AppHttpApiService);

  private cache$?: Observable<GoodsCategoryOption[]>;

  options(): Observable<GoodsCategoryOption[]> {
    if (!this.cache$) {
      const body = {
        filter: { status: 1 },
        pagination: { page: 1, size: PAGE_SIZE },
        sorts: [{ field: 'categoryCode', direction: 'ASC' }],
      };
      this.cache$ = this.http
        .post<QualityPageResponse<GoodsCategoryRow>, typeof body>(null, body, apiDtnn.goodsCategory.search, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID),
        })
        .pipe(
          map((page) => this.toOptions(page?.content ?? [])),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.cache$;
  }

  /** Bỏ dòng thiếu `id` — không có id thì không lưu xuống `GOODS_CATEGORY_ID` được. */
  private toOptions(rows: GoodsCategoryRow[]): GoodsCategoryOption[] {
    const options: GoodsCategoryOption[] = [];
    for (const row of rows) {
      if (row.id == null) {
        continue;
      }
      options.push({
        id: row.id,
        categoryCode: (row.categoryCode ?? '').trim(),
        categoryName: (row.categoryName ?? row.goodsClassName ?? '').trim(),
      });
    }
    return options;
  }
}
