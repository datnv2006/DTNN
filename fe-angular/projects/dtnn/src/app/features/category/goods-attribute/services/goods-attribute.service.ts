import { HttpBackend, HttpClient, HttpContext, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import { TokenService } from '@core/services/token.service';
import { TranslateService } from '@ngx-translate/core';
import { catchError, map, Observable, of, shareReplay } from 'rxjs';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import {
  GOODS_ATTRIBUTE_REQUEST_ID,
  buildGoodsCategoryDisplayLabel,
  buildGoodsNameOptions,
  buildSpecOptions,
  ensureDisplayLabel,
  getGoodsCategoryOptions,
  GoodsRow,
  normalizeCode,
  OptionItem,
} from '../constants/goods-attribute.const';
import {
  GoodsAttribute,
  GoodsAttributePageResponse,
  GoodsAttributeSearchParams,
} from '../dto/goods-attribute.dto';

/**
 * Service gọi API backend Danh mục thuộc tính hàng hóa (category-service).
 * Tuân thủ chuẩn kiến trúc base fe-angular (tương tự doc-type.service.ts):
 * - Không nuốt lỗi HTTP bằng catchError fake
 * - Trả Observable chuẩn để Form/Facade bắt đúng error và next
 */
function isTruthyValue(val: unknown): boolean {
  return val === true || val === 1 || val === '1' || val === 'true';
}

/**
 * Service gọi API backend Danh mục thuộc tính hàng hóa (category-service).
 * Tuân thủ chuẩn kiến trúc base fe-angular (tương tự doc-type.service.ts):
 * - Không nuốt lỗi HTTP bằng catchError fake
 * - Trả Observable chuẩn để Form/Facade bắt đúng error và next
 */
@Injectable({
  providedIn: 'root',
})
export class GoodsAttributeService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpBackend = inject(HttpBackend);
  private readonly tokenService = inject(TokenService);
  private readonly translate = inject(TranslateService);
  private readonly rawHttp = new HttpClient(this.httpBackend);

  /**
   * Chuẩn hóa dữ liệu API để đồng bộ cả 2 chuẩn naming (CamelCase backend & tiếng Việt frontend).
   */
  normalizeItem(item: GoodsAttribute): GoodsAttribute {
    if (!item) {
      return item;
    }
    const code = item.attributeCode ?? item.maThuocTinh ?? '';
    const name = item.attributeName ?? item.tenThuocTinh ?? '';
    const type = item.dataType ?? item.kieuDuLieu ?? '';
    const unit = item.measureUnit ?? item.donViDo ?? '';
    const goodsCategoryId = item.goodsCategoryId ?? null;
    const goodsCategoryName = item.goodsCategoryName ?? '';
    const goodsCategoryCode = item.goodsCategoryCode ?? '';
    const statusVal = item.status ?? item.trangThaiHl ?? 1;
    const desc = item.description ?? item.moTa ?? '';
    const files = item.fileDinhKem ?? [];
    const req = isTruthyValue(item.isRequired) || isTruthyValue(item.batBuoc);
    const sys = isTruthyValue(item.isSystem) || isTruthyValue(item.thuocTinhHeThong);
    const list = item.values ?? item.giaTri ?? [];

    return {
      ...item,
      attributeCode: code,
      maThuocTinh: code,
      attributeName: name,
      tenThuocTinh: name,
      dataType: type,
      kieuDuLieu: type,
      measureUnit: unit,
      donViDo: unit,
      goodsCategoryId,
      goodsCategoryName,
      goodsCategoryCode,
      status: Number(statusVal),
      trangThaiHl: Number(statusVal),
      description: desc,
      moTa: desc,
      isRequired: req ? 1 : 0,
      batBuoc: req,
      specGoodsId: item.specGoodsId ?? null,
      isSystem: sys ? 1 : 0,
      thuocTinhHeThong: sys,
      values: list,
      giaTri: list,
      fileDinhKem: files,
    };
  }

  /**
   * Tìm kiếm phân trang và lọc thuộc tính hàng hóa.
   */
  search(params: GoodsAttributeSearchParams): Observable<GoodsAttributePageResponse> {
    const body = {
      filter: {
        ...(params.quickSearch ? { quickSearch: params.quickSearch.trim() } : {}),
        ...(params.attributeCode ? { code: normalizeCode(params.attributeCode) } : {}),
        ...(params.maThuocTinh ? { code: normalizeCode(params.maThuocTinh) } : {}),
        ...(params.attributeName ? { name: params.attributeName } : {}),
        ...(params.tenThuocTinh ? { name: params.tenThuocTinh } : {}),
        ...(params.dataType ? { dataType: params.dataType } : {}),
        ...(params.kieuDuLieu ? { dataType: params.kieuDuLieu } : {}),
        ...(params.goodsCategoryId ? { goodsCategoryId: params.goodsCategoryId } : {}),
      },
      pagination: {
        page: params.page,
        size: params.pageSize,
      },
      sorts: [
        {
          field: params.sortField || 'createdAt',
          direction: (params.sortDirection || 'DESC').toUpperCase(),
        },
      ],
    };

    return this.http
      .post<GoodsAttributePageResponse, typeof body>(null, body, apiDtnn.goodsAttribute.search, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.SEARCH),
      })
      .pipe(
        map((res) => {
          if (res?.content) {
            res.content = res.content.map((item) => this.normalizeItem(item));
          }
          return res;
        }),
      );
  }

  /**
   * Lấy chi tiết thuộc tính hàng hóa theo ID (kèm danh sách giá trị con).
   */
  getById(id: number): Observable<GoodsAttribute> {
    return this.http
      .get<GoodsAttribute>(null, apiDtnn.goodsAttribute.byId, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.SEARCH),
        id,
      })
      .pipe(map((res) => this.normalizeItem(res)));
  }

  /**
   * Thêm mới thuộc tính hàng hóa.
   */
  create(data: GoodsAttribute): Observable<GoodsAttribute> {
    return this.http.post<GoodsAttribute, GoodsAttribute>(null, data, apiDtnn.goodsAttribute.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.CREATE),
    });
  }

  /**
   * Cập nhật thuộc tính hàng hóa.
   */
  update(data: GoodsAttribute): Observable<GoodsAttribute> {
    return this.http.put<GoodsAttribute, GoodsAttribute>(null, data, apiDtnn.goodsAttribute.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Xóa mềm thuộc tính hàng hóa.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.goodsAttribute.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.DELETE),
      id,
    });
  }

  /**
   * Nhập dữ liệu từ file Excel (Backend trả về trực tiếp file log BINARY kèm header thống kê).
   * Sử dụng rawHttp để tránh ExceptionHandler tự động bật toast thô "400 Bad Request" ngoài màn hình,
   * để dialog tự đọc chi tiết lỗi và hiển thị inline chính xác cho người dùng.
   */
  importExcel(file: File): Observable<HttpResponse<Blob>> {
    const formData = new FormData();
    formData.append('file', file);
    const token = this.tokenService.getAccessToken();
    const headers: Record<string, string> = {};
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    return this.rawHttp.post(apiDtnn.goodsAttribute.import, formData, {
      headers,
      responseType: 'blob',
      observe: 'response',
    });
  }

  /**
   * Xuất file Excel (.xlsx) từ Backend.
   */
  exportExcel(params: GoodsAttributeSearchParams): Observable<Blob> {
    const body = {
      filter: {
        ...(params.quickSearch ? { quickSearch: params.quickSearch.trim() } : {}),
        ...(params.attributeCode ? { code: normalizeCode(params.attributeCode) } : {}),
        ...(params.maThuocTinh ? { code: normalizeCode(params.maThuocTinh) } : {}),
        ...(params.attributeName ? { name: params.attributeName } : {}),
        ...(params.tenThuocTinh ? { name: params.tenThuocTinh } : {}),
        ...(params.dataType ? { dataType: params.dataType } : {}),
        ...(params.kieuDuLieu ? { dataType: params.kieuDuLieu } : {}),
        ...(params.goodsCategoryId ? { goodsCategoryId: params.goodsCategoryId } : {}),
      },
      pagination: {
        page: 0,
        size: 99999,
      },
    };

    return this.http.post<Blob, typeof body>(null, body, apiDtnn.goodsAttribute.export, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Tải file Excel mẫu (.xlsx) từ Backend.
   */
  downloadTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.goodsAttribute.template, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Dịch tên loại hàng hóa áp dụng nếu có trong từ điển, nếu không thì lấy giá trị trong DB.
   * Ưu tiên lấy từ DB, nếu có trong từ điển thì dịch, không có thì dùng trong DB.
   */
  resolveGoodsLabel(code?: string | null, name?: string | null): string {
    const rawCode = (code || '').trim();
    const rawName = (name || '').trim();

    if (!(rawCode || rawName)) {
      return '';
    }

    // 1. Kiểm tra trong từ điển i18n
    const candidateKeys: string[] = [];
    if (rawCode) {
      const camelCaseCode = rawCode.toLowerCase().replace(/_([a-z0-9])/g, (_, letter) => letter.toUpperCase());

      candidateKeys.push(
        `goodsAttribute.goodsCategoryOptions.${rawCode}`,
        `goodsAttribute.goodsCategoryOptions.${camelCaseCode}`,
        `goodsAttribute.goodsCategoryOptions.${rawCode.toLowerCase()}`,
        `goods.${rawCode}`,
        `goods.${camelCaseCode}`,
        `goods.${rawCode.toLowerCase()}`,
      );
    }

    if (rawName) {
      candidateKeys.push(`goodsAttribute.goodsCategoryOptions.${rawName}`, `goods.${rawName}`);
    }

    for (const key of candidateKeys) {
      const translated = this.translate.instant(key);
      if (translated && translated !== key) {
        return translated;
      }
    }

    // 2. Không có trong từ điển thì dùng trực tiếp giá trị trong DB
    return rawName || rawCode;
  }

  private goodsCategoryOptions$?: Observable<OptionItem<number | null>[]>;

  /**
   * Lấy danh sách loại hàng hóa áp dụng từ bảng GOODS_CATEGORY (lọc status = 1).
   * Tự động cache bằng shareReplay(1) để các dialog mở ra có dữ liệu ngay lập tức.
   */
  private parseGoodsList(goodsList: any): any[] {
    if (Array.isArray(goodsList)) {
      return goodsList;
    }
    if (Array.isArray(goodsList?.data)) {
      return goodsList.data;
    }
    if (Array.isArray(goodsList?.content)) {
      return goodsList.content;
    }
    return [];
  }

  private mapGoodsCategoryItem(g: any): OptionItem<number | null> | null {
    const id = (g?.['id'] ?? g?.['goodsCategoryId'] ?? g?.['goodsId']) as number | undefined;
    if (id === undefined || id === null) {
      return null;
    }
    const code = (g['categoryCode'] || g['goodsCategoryCode'] || g['goodsCode'] || g['code'] || '') as string;
    const name = (g['goodsClassName'] ||
      g['categoryName'] ||
      g['goodsCategoryName'] ||
      g['goodsName'] ||
      g['name'] ||
      '') as string;
    const label = this.resolveGoodsLabel(code, name);
    // `label` giữ nguyên TÊN cho cột lưới; `displayLabel` là `mã - tên` chỉ dùng cho dropdown.
    return { value: id, label, displayLabel: buildGoodsCategoryDisplayLabel(code, label), rawName: name };
  }

  /**
   * Lấy danh sách loại hàng hóa áp dụng từ bảng GOODS_CATEGORY (lọc status = 1).
   * Tự động cache bằng shareReplay(1) để các dialog mở ra có dữ liệu ngay lập tức.
   */
  getGoodsCategoryOptions(refresh = false): Observable<OptionItem<number | null>[]> {
    if (!this.goodsCategoryOptions$ || refresh) {
      this.goodsCategoryOptions$ = this.http.get<any>(null, apiDtnn.goodsAttribute.goodsCategories).pipe(
        map((goodsList) => {
          const allLabel = this.translate.instant('goodsAttribute.goodsCategoryOptions.all') || 'Tất cả';
          const options: OptionItem<number | null>[] = [{ value: 0, label: allLabel }];
          const list = this.parseGoodsList(goodsList);
          for (const g of list) {
            const item = this.mapGoodsCategoryItem(g);
            if (item) {
              options.push(item);
            }
          }
          if (options.length === 1) {
            return getGoodsCategoryOptions(this.translate);
          }
          return options;
        }),
        catchError(() => of(getGoodsCategoryOptions(this.translate))),
        // Đặt SAU catchError để nhánh fallback (API lỗi / rỗng) cũng có `displayLabel`,
        // nếu không dropdown đang khai `optionLabel: 'displayLabel'` sẽ hiện toàn dòng trắng.
        map((options) => ensureDisplayLabel(options)),
        shareReplay(1),
      );
    }
    return this.goodsCategoryOptions$;
  }

  private readonly goodsRowsCache = new Map<string, Observable<GoodsRow[]>>();

  /**
   * Dòng Danh mục hàng DTQG **mọi cấp** của một Loại hàng hóa áp dụng (`goodsCategoryId` rỗng = mọi loại),
   * chỉ bản ghi Hiệu lực. MỘT request, cache theo loại — Tên hàng (cấp 2) và Quy cách/chủng loại (cấp 3)
   * cùng lọc ra từ đây (xem `getGoodsOptions` / `getSpecOptions`).
   * `GoodsDto` của category-service trả `id`/`name`/`parentId`.
   */
  getGoodsRows(goodsCategoryId?: number | null): Observable<GoodsRow[]> {
    const categoryId = goodsCategoryId && goodsCategoryId > 0 ? goodsCategoryId : null;
    const key = categoryId === null ? '' : String(categoryId);
    const cached = this.goodsRowsCache.get(key);
    if (cached) {
      return cached;
    }
    const body = {
      filter: { status: 1, goodsCategoryId: categoryId },
      pagination: { page: 1, size: 1000 },
      sorts: [{ field: 'goodsName', direction: 'ASC' }],
    };
    const request = this.http
      .post<{ content?: GoodsRow[] }, typeof body>(null, body, apiDtnn.goods.search, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.GOODS_OPTIONS),
      })
      .pipe(
        map((page) => page?.content ?? []),
        // Lỗi thì KHÔNG giữ trong cache — không thì một lần mạng chập chờn để ô chỉ còn "Tất cả" tới khi F5.
        catchError(() => {
          this.goodsRowsCache.delete(key);
          return of([] as GoodsRow[]);
        }),
        shareReplay(1),
      );
    this.goodsRowsCache.set(key, request);
    return request;
  }

  private allLabel(): string {
    return this.translate.instant('goodsAttribute.goodsCategoryOptions.all') || 'Tất cả';
  }

  /**
   * Ô **Tên hàng**: mặt hàng cấp 2 (không có `parentId`) của Loại hàng hóa áp dụng, luôn có lựa chọn
   * **Tất cả** (value `0` → gửi `goodsId = null`).
   */
  getGoodsOptions(goodsCategoryId?: number | null): Observable<OptionItem<number>[]> {
    return this.getGoodsRows(goodsCategoryId).pipe(map((rows) => buildGoodsNameOptions(rows, this.allLabel())));
  }

  /**
   * Ô **Quy cách/chủng loại**: hàng cấp 3 có `parentId` = Tên hàng đã chọn, luôn có **Tất cả**
   * (value `0` → gửi `specGoodsId = null`).
   */
  getSpecOptions(goodsCategoryId: number | null | undefined, goodsId: number | null | undefined): Observable<OptionItem<number>[]> {
    return this.getGoodsRows(goodsCategoryId).pipe(map((rows) => buildSpecOptions(rows, goodsId, this.allLabel())));
  }

  /**
   * Upload tệp đính kèm lên server (MinIO/Storage).
   */
  uploadFile(
    file: File,
  ): Observable<{ key: string; name?: string; originalFilename?: string; size?: number; contentType?: string }> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<
      { key: string; name?: string; originalFilename?: string; size?: number; contentType?: string },
      FormData
    >(null, formData, apiDtnn.goodsAttribute.uploadFile, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.UPLOAD),
    });
  }

  /**
   * Tải tệp đính kèm theo key hoặc fileId.
   */
  downloadFile(key?: string, filename?: string, fileId?: number): Observable<Blob> {
    const params: string[] = [];
    if (key) {
      params.push(`key=${encodeURIComponent(key)}`);
    }
    if (filename) {
      params.push(`filename=${encodeURIComponent(filename)}`);
    }
    if (fileId) {
      params.push(`fileId=${encodeURIComponent(fileId)}`);
    }
    const query = params.length > 0 ? `?${params.join('&')}` : '';
    return this.http.get<Blob>(null, `${apiDtnn.goodsAttribute.downloadFile}${query}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_ATTRIBUTE_REQUEST_ID.DOWNLOAD),
      responseType: 'blob' as 'json',
    });
  }
}
