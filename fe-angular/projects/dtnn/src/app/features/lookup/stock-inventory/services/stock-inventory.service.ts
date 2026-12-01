import { HttpContext, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { STOCK_INVENTORY_DEFAULT_SORTS, STOCK_INVENTORY_REQUEST_ID } from '../constants/stock-inventory.const';
import type {
  GoodsCategoryTreeDto,
  StockInventory,
  StockInventoryCriteria,
  StockInventoryPageResponse,
  StockInventorySerial,
  WarehouseTreeNodeDto,
} from '../dto/stock-inventory.dto';

/** Chỉ gọi HTTP (Rule §3). Trang gửi đi đã là **1-based** — facade cộng sẵn. */
@Injectable()
export class StockInventoryService {
  private readonly http = inject(AppHttpApiService);

  search(
    criteria: StockInventoryCriteria,
    page: number,
    size: number,
  ): Observable<StockInventoryPageResponse<StockInventory>> {
    const body = this.body(criteria, { page, size });
    return this.http.post<StockInventoryPageResponse<StockInventory>, typeof body>(
      null,
      body,
      apiDtnn.stockInventoryLookup.search,
      this.ctx(STOCK_INVENTORY_REQUEST_ID.SEARCH),
    );
  }

  serials(id: number, page: number, size: number): Observable<StockInventoryPageResponse<StockInventorySerial>> {
    return this.http.get<StockInventoryPageResponse<StockInventorySerial>>(null, apiDtnn.stockInventoryLookup.serials, {
      ...this.ctx(STOCK_INVENTORY_REQUEST_ID.SERIALS),
      id,
      page,
      size,
    });
  }

  /** Trả BINARY — cần header `Content-Disposition` nên `observe: 'response'`. */
  export(criteria: StockInventoryCriteria): Observable<HttpResponse<Blob>> {
    const body = this.body(criteria);
    return this.http.post<HttpResponse<Blob>, typeof body>(null, body, apiDtnn.stockInventoryLookup.export, {
      ...this.ctx(STOCK_INVENTORY_REQUEST_ID.EXPORT),
      responseType: 'blob',
      observe: 'response',
    });
  }

  warehouseTree(): Observable<WarehouseTreeNodeDto[]> {
    return this.http.get<WarehouseTreeNodeDto[]>(
      null,
      apiDtnn.warehouse.tree,
      this.ctx(STOCK_INVENTORY_REQUEST_ID.WAREHOUSE_TREE),
    );
  }

  goodsTree(): Observable<GoodsCategoryTreeDto[]> {
    return this.http.get<GoodsCategoryTreeDto[]>(
      null,
      apiDtnn.goods.getTree,
      this.ctx(STOCK_INVENTORY_REQUEST_ID.GOODS_TREE),
    );
  }

  private body(criteria: StockInventoryCriteria, pagination?: { page: number; size: number }) {
    const keyword = criteria.keyword?.trim();
    return {
      filter: {
        keyword: keyword || undefined,
        warehouseId: criteria.warehouseId ?? undefined,
        goodsIds: criteria.goodsIds?.length ? criteria.goodsIds : undefined,
      },
      ...(pagination ? { pagination } : {}),
      sorts: STOCK_INVENTORY_DEFAULT_SORTS,
    };
  }

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }
}
