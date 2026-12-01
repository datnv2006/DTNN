import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, map, shareReplay } from 'rxjs';

/** Node cây kho của `GET /category/api/warehouse/tree`. */
export interface WarehouseTreeNode {
  id: number;
  code: string;
  name: string;
  whLevel: 'DEPT' | 'BRANCH' | 'SITE' | 'BUILDING' | 'COMPARTMENT' | 'LOT';
  parentId: number | null;
  children?: WarehouseTreeNode[];
}

const REQUEST_ID = {
  WAREHOUSE_TREE: 'STOCK_CARD_WAREHOUSE_TREE',
} as const;

/**
 * Nguồn cây Kho cho màn Thẻ kiểm kê (cascade Điểm kho → Nhà kho → Ngăn → Lô).
 *
 * Cây kho thuộc `category-service` (backend/CLAUDE.md §1b) nên gọi thẳng sang đó. `shareReplay` để một
 * màn mở nhiều lần (danh sách + chi tiết) chỉ gọi API một lần; service khai ở `providers` của route nên
 * cache chết theo màn, rời màn là sạch. Loại hàng lấy từ `GoodsCategoryOptionService` dùng chung của
 * nhóm Lưu kho, không ở đây.
 */
@Injectable()
export class StockCardOptionService {
  private readonly http = inject(AppHttpApiService);

  private warehouseTreeCache$?: Observable<WarehouseTreeNode[]>;

  /** CÂY kho nguyên bản — màn cần chọn lần lượt nhiều cấp nên dùng cây thô, không làm phẳng. */
  warehouseTree(): Observable<WarehouseTreeNode[]> {
    if (!this.warehouseTreeCache$) {
      this.warehouseTreeCache$ = this.http
        .get<WarehouseTreeNode[]>(null, apiDtnn.warehouse.tree, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.WAREHOUSE_TREE),
        })
        .pipe(
          map((roots) => roots ?? []),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.warehouseTreeCache$;
  }
}
