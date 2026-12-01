import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, catchError, forkJoin, map, of, shareReplay, switchMap } from 'rxjs';
import type { GoodsCategoryTreeNode } from '../../../category/goods/dto/goods.dto';
import type { QualityOption, QualityPageResponse } from '../dto/quality-common.dto';

/** Bản ghi thô của `GET /category/api/ap-domain/by-type-active?type=` (Danh mục dùng chung). */
interface ApDomainRow {
  id?: number | null;
  type?: string | null;
  code?: string | null;
  name?: string | null;
  value?: string | null;
  status?: number | null;
}

/** Bản ghi thô của `POST /category/api/goods-category/search`. */
interface GoodsCategoryRow {
  id?: number | null;
  categoryCode?: string | null;
  categoryName?: string | null;
  goodsClassName?: string | null;
}

/**
 * Bản ghi thô của `POST /category/api/goods/search`.
 *
 * `GoodsDto` của category-service đặt tên khóa là `id` / `code` / `name` (KHÔNG phải
 * `goodsId` / `goodsName` như cột DB). Khai cả hai bộ tên để đọc được mọi bản backend; đọc nhầm
 * một bộ là dropdown "Tên hàng hóa" rỗng mà không có lỗi nào — đã xảy ra 2026-09-14.
 */
interface GoodsRow {
  id?: number | null;
  code?: string | null;
  name?: string | null;
  goodsId?: number | null;
  goodsCode?: string | null;
  goodsName?: string | null;
  goodsCategoryId?: number | null;
}

/** Node cây kho của `GET /category/api/warehouse/tree`. */
export interface WarehouseTreeNode {
  id: number;
  code: string;
  name: string;
  whLevel: 'DEPT' | 'BRANCH' | 'SITE' | 'BUILDING' | 'COMPARTMENT' | 'LOT';
  parentId: number | null;
  children?: WarehouseTreeNode[];
}

/** Một lựa chọn kho, tách sẵn tên tổ tiên để lưới hiện đủ cột Chi cục · Điểm kho · Ngăn/Lô. */
export interface QualityWarehouseOption extends QualityOption<number> {
  branchName: string;
  siteName: string;
  binName: string;
}

/** Danh mục vài chục dòng — lấy một trang đủ lớn thay vì cuộn phân trang. */
const OPTION_PAGE_SIZE = 200;

/**
 * QCVN-TCVN không phải "vài chục dòng": DB 27/10 có ~1.100 văn bản hiệu lực. Lấy theo `OPTION_PAGE_SIZE` là ô
 * "Tiêu chuẩn áp dụng" chỉ xổ 200 văn bản mới nhất và Văn bản pháp lý tra không ra — md: xổ danh sách của Danh mục.
 */
const REGULATION_PAGE_SIZE = 5000;

/** Bản ghi thô của `POST /category/api/doc-type/search`. */
interface DocTypeRow {
  id?: number | null;
  code?: string | null;
  name?: string | null;
  status?: number | null;
  docGroup?: string | null;
}

const REQUEST_ID = {
  GOODS_CATEGORY: 'QUALITY_GOODS_CATEGORY',
  GOODS_NAMES: 'QUALITY_GOODS_NAMES',
  GOODS: 'QUALITY_GOODS',
  WAREHOUSE_TREE: 'QUALITY_WAREHOUSE_TREE',
  GOODS_TREE: 'QUALITY_GOODS_TREE',
  REGULATION_TYPE: 'QUALITY_REGULATION_TYPE',
  GOODS_DETAIL: 'QUALITY_GOODS_DETAIL',
  AP_DOMAIN: 'QUALITY_AP_DOMAIN',
  DOC_TYPE: 'QUALITY_DOC_TYPE',
} as const;

/**
 * Nguồn dropdown dùng chung cho cả 7 màn của phân hệ chất lượng: Loại hàng, Tên hàng, cây Kho,
 * QCVN-TCVN.
 *
 * Cả 4 danh mục đều thuộc `category-service` (backend/CLAUDE.md §1b) nên gọi thẳng sang đó chứ
 * không proxy qua `control-quality`. `shareReplay` để một màn mở nhiều dialog/lưới chỉ gọi API một
 * lần; service khai ở `providers` của route nên cache chết theo màn, rời màn là sạch.
 *
 * ⚠️ Chỉ lấy bản ghi `status = 1`: danh mục đã ngừng dùng không được phép chọn khi lập chứng từ mới.
 */
@Injectable()
export class QualityOptionService {
  private readonly http = inject(AppHttpApiService);

  private goodsCategoryCache$?: Observable<QualityOption<number>[]>;
  private warehouseCache$?: Observable<QualityWarehouseOption[]>;
  private warehouseTreeCache$?: Observable<WarehouseTreeNode[]>;
  private goodsTreeCache$?: Observable<GoodsCategoryTreeNode[]>;
  private regulationCache$?: Observable<QualityOption<number>[]>;
  private docTypeCache$?: Observable<QualityOption<string>[]>;
  /** Danh mục dùng chung (`AP_DOMAIN`) cache theo `type`. */
  private readonly domainCache = new Map<string, Observable<QualityOption<string>[]>>();
  /** Tên hàng phụ thuộc loại hàng nên cache theo khóa `goodsCategoryId` (rỗng = tất cả). */
  private readonly goodsNameCache = new Map<string, Observable<QualityOption<string>[]>>();
  /** Cùng khóa cache như trên nhưng trả `goodsId` — xem `goodsOptions()`. */
  private readonly goodsCache = new Map<string, Observable<QualityOption<number>[]>>();

  /** Loại hàng (`GOODS_CATEGORY`) — value là id để lưu xuống `GOODS_CATEGORY_ID`. */
  goodsCategories(): Observable<QualityOption<number>[]> {
    if (!this.goodsCategoryCache$) {
      const body = {
        filter: { status: 1 },
        pagination: { page: 1, size: OPTION_PAGE_SIZE },
        sorts: [{ field: 'categoryCode', direction: 'ASC' }],
      };
      this.goodsCategoryCache$ = this.http
        .post<QualityPageResponse<GoodsCategoryRow>, typeof body>(null, body, apiDtnn.goodsCategory.search, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS_CATEGORY),
        })
        .pipe(
          map((page) =>
            (page?.content ?? [])
              .filter((row): row is GoodsCategoryRow & { id: number } => row.id != null)
              .map((row) => ({
                value: row.id,
                label: (row.categoryName ?? row.goodsClassName ?? row.categoryCode ?? '').trim(),
              })),
          ),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.goodsCategoryCache$;
  }

  /**
   * Tên hàng (`GOODS.active-names`) — trả về danh sách TÊN chứ không phải id vì endpoint danh mục
   * chỉ cấp tên; các bảng chứng từ của phân hệ lưu `GOODS_ID` thì dùng `goodsOptions()`.
   */
  goodsNames(goodsCategoryId?: number | null): Observable<QualityOption<string>[]> {
    const key = goodsCategoryId == null ? '' : String(goodsCategoryId);
    const cached = this.goodsNameCache.get(key);
    if (cached) {
      return cached;
    }
    const url = goodsCategoryId
      ? `${apiDtnn.goods.activeNames}?goodsCategoryId=${goodsCategoryId}`
      : apiDtnn.goods.activeNames;
    const request = this.http
      .get<string[]>(null, url, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS_NAMES),
      })
      .pipe(
        map((names) => (names ?? []).map((name) => ({ value: name, label: name }))),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    this.goodsNameCache.set(key, request);
    return request;
  }

  /**
   * Mặt hàng (`GOODS`) theo loại hàng — value là `goodsId` để lưu xuống cột `GOODS_ID`.
   *
   * Khác `goodsNames()` ở chỗ trả về KHÓA chứ không phải tên: bảng nào lưu `GOODS_ID` thì phải
   * dùng hàm này, lưu tên thì đổi tên hàng ở danh mục là chứng từ cũ trỏ vào hư không.
   * `goodsCategoryId` được backend lọc từ 2026-09-13 (`GoodsFilterRequest.goodsCategoryId`); bản
   * backend cũ hơn bỏ qua field này và trả về toàn bộ danh mục.
   */
  goodsOptions(goodsCategoryId?: number | null): Observable<QualityOption<number>[]> {
    const key = goodsCategoryId == null ? '' : String(goodsCategoryId);
    const cached = this.goodsCache.get(key);
    if (cached) {
      return cached;
    }
    const body = {
      filter: { status: 1, goodsCategoryId: goodsCategoryId ?? null },
      pagination: { page: 1, size: OPTION_PAGE_SIZE },
      sorts: [{ field: 'goodsName', direction: 'ASC' }],
    };
    const request = this.http
      .post<QualityPageResponse<GoodsRow>, typeof body>(null, body, apiDtnn.goods.search, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS),
      })
      .pipe(
        map((page) =>
          (page?.content ?? [])
            .map((row) => ({
              value: row.goodsId ?? row.id ?? null,
              label: (row.goodsName ?? row.name ?? row.goodsCode ?? row.code ?? '').trim(),
            }))
            .filter((option): option is QualityOption<number> => option.value != null && !!option.label),
        ),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    this.goodsCache.set(key, request);
    return request;
  }

  /**
   * CÂY kho nguyên bản — dùng khi màn cần cascade nhiều cấp (Điểm kho → Kho → Ngăn → Lô).
   *
   * `warehouseBins()` đã làm phẳng xuống còn ngăn/lô nên không dựng lại được quan hệ cha-con;
   * màn Biên bản kiểm tra kho phải chọn lần lượt 4 cấp nên cần cây thô. Dùng chung một
   * `warehouseCache$` để hai hàm không gọi API hai lần.
   */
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

  /**
   * Cây Loại hàng → Tên hàng của Danh mục hàng DTQG (`GET /category/api/goods/tree`) — nguồn cây lọc của màn Yêu cầu về
   * nhà kho. Trả cây THÔ cả bản ghi ngừng dùng; phần lọc Hiệu lực làm ở `buildGoodsFilterTree`.
   */
  goodsTree(): Observable<GoodsCategoryTreeNode[]> {
    if (!this.goodsTreeCache$) {
      this.goodsTreeCache$ = this.http
        .get<GoodsCategoryTreeNode[]>(null, apiDtnn.goods.getTree, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS_TREE),
        })
        .pipe(
          map((roots) => roots ?? []),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.goodsTreeCache$;
  }

  /** Ngăn/lô kho — đơn vị bảo quản thực tế, kèm tên Chi cục + Điểm kho của tổ tiên. */
  warehouseBins(): Observable<QualityWarehouseOption[]> {
    if (!this.warehouseCache$) {
      this.warehouseCache$ = this.http
        .get<WarehouseTreeNode[]>(null, apiDtnn.warehouse.tree, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.WAREHOUSE_TREE),
        })
        .pipe(
          map((roots) => this.flattenWarehouse(roots ?? [])),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.warehouseCache$;
  }

  /** QCVN - TCVN (`REGULATION_TYPES`) — cột "Văn bản pháp lý" của bộ chỉ tiêu. */
  regulationTypes(): Observable<QualityOption<number>[]> {
    if (!this.regulationCache$) {
      const body = {
        filter: { status: 1 },
        pagination: { page: 1, size: REGULATION_PAGE_SIZE },
        sorts: [{ field: 'createdAt', direction: 'DESC' }],
      };
      this.regulationCache$ = this.http
        .post<QualityPageResponse<Record<string, unknown>>, typeof body>(
          null,
          body,
          apiDtnn.regulationType.search,
          { context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.REGULATION_TYPE) },
        )
        .pipe(
          map((page) => this.toRegulationOptions(page?.content ?? [])),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.regulationCache$;
  }

  /**
   * "Văn bản pháp lý" của một tên hàng = Số/Ký hiệu văn bản QCVN-TCVN mà hàng khai ở "Quy chuẩn, tiêu chuẩn"
   * (md 21/10: "Tự điền theo Tên hàng hóa") — cùng nguồn với `legalDocOf` của backend, để form hiện đúng giá trị sẽ lưu.
   * Hàng chưa khai hoặc gọi lỗi → chuỗi rỗng.
   */
  goodsLegalDoc(goodsId: number): Observable<string> {
    return this.http
      .get<{ regulationTypeId?: number | null }>(null, apiDtnn.goods.getDetail, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.GOODS_DETAIL),
        id: goodsId,
      })
      .pipe(
        switchMap((goods) => {
          const regulationId = goods?.regulationTypeId;
          return regulationId == null
            ? of('')
            : this.regulationTypes().pipe(map((options) => options.find((o) => o.value === regulationId)?.label ?? ''));
        }),
        catchError(() => of('')),
      );
  }

  /**
   * Danh mục dùng chung (`AP_DOMAIN`) theo `type` — value là `CODE`, label là `NAME`.
   *
   * Tài liệu nghiệp vụ chốt nguồn của Tỉ lệ tấm / Điều kiện áp dụng / Loại chỉ tiêu là "Danh mục
   * dùng chung" (`TYLETAM` · `DKAPDUNG` · `LOAI_CHI_TIEU`), nhưng seed hiện tại chưa có 3 loại đó.
   * Vì vậy: gọi API trước, danh mục RỖNG hoặc LỖI thì rơi về `fallback` (đúng 5 mốc / 2 mã của
   * prototype) — màn không bao giờ hiện dropdown trống, còn khi quản trị khai danh mục trên server
   * thì tự đổ về mà không phải sửa code.
   *
   * ⚠️ `fallback` phải dùng cùng bộ MÃ với dữ liệu đang lưu (vd `NhapHang`/`XuatHang`), nếu không
   * bản ghi cũ mở lên sẽ không khớp lựa chọn nào.
   */
  domainOptions(type: string, fallback: QualityOption<string>[]): Observable<QualityOption<string>[]> {
    const cached = this.domainCache.get(type);
    if (cached) {
      return cached;
    }
    const request = this.http
      .get<ApDomainRow[]>(null, apiDtnn.apDomain.byTypeActive, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.AP_DOMAIN),
        type,
      })
      .pipe(
        map((rows) =>
          (rows ?? [])
            .filter((row) => !!(row.code ?? '').trim())
            .map((row) => ({
              value: (row.code ?? '').trim(),
              label: (row.name ?? row.value ?? row.code ?? '').trim(),
            })),
        ),
        map((options) => (options.length ? options : fallback)),
        catchError(() => of(fallback)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    this.domainCache.set(type, request);
    return request;
  }

  /**
   * Bộ Loại kiểm tra dùng chung cho cả Lương thực và Vật tư:
   * Hợp của cả 2 loại `INSPECTION_KIND_LT` và `INSPECTION_KIND_VT` trong `AP_DOMAIN`.
   */
  inspectionKinds(fallback: QualityOption<string>[]): Observable<QualityOption<string>[]> {
    return forkJoin([
      this.domainOptions('INSPECTION_KIND_LT', []),
      this.domainOptions('INSPECTION_KIND_VT', []),
    ]).pipe(
      map(([lt, vt]) => {
        const merged = new Map<string, QualityOption<string>>();
        for (const opt of [...lt, ...vt]) {
          if (opt.value && !merged.has(opt.value)) {
            merged.set(opt.value, opt);
          }
        }
        const result = Array.from(merged.values());
        return result.length ? result : fallback;
      }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
  }

  /** Danh mục rỗng dùng khi chưa cần gọi API — giữ template khỏi phải xử lý `undefined`. */
  empty<T>(): Observable<QualityOption<T>[]> {
    return of([]);
  }

  /**
   * Nhãn ô "Tiêu chuẩn áp dụng" = SỐ/KÝ HIỆU văn bản của Danh mục QCVN-TCVN (md: "bấm ô xổ danh sách Số/Ký hiệu văn bản").
   *
   * `RegulationTypeDto` của category-service đặt tên khóa là `symbol` (Số/Ký hiệu), `docCode`, `docName` — màn Danh mục
   * hàng cũng đọc `symbol`. Trước đây chỉ dò `regulationCode/code/standardCode` + `regulationName/name/standardName` nên
   * không khóa nào khớp và nhãn rơi về số `id`. Vẫn dò thêm các tên khóa cũ để chịu được bản backend khác; sai tên thì
   * nhãn hiện số id mà không có lỗi nào báo.
   */
  private toRegulationOptions(rows: Record<string, unknown>[]): QualityOption<number>[] {
    const pick = (row: Record<string, unknown>, keys: string[]): string => {
      for (const key of keys) {
        const value = row[key];
        if (typeof value === 'string' && value.trim()) {
          return value.trim();
        }
      }
      return '';
    };
    const options: QualityOption<number>[] = [];
    for (const row of rows) {
      const id = row['id'];
      if (typeof id !== 'number') {
        continue;
      }
      const symbol = pick(row, ['symbol', 'docCode', 'regulationCode', 'code', 'standardCode']);
      const name = pick(row, ['docName', 'regulationName', 'name', 'standardName']);
      options.push({ value: id, label: symbol || name || String(id) });
    }
    return options;
  }

  /**
   * Danh mục chứng từ (loại biên bản/phiếu) — nạp động từ category-service (`DOC_TYPE`, status = 1, docGroup = 'QUALITY').
   * KHÔNG bao gồm Sổ theo dõi bảo quản (`STD`) theo đặc tả tra-cuu-nhat-ky-bao-quan.md:127.
   */
  docTypes(): Observable<QualityOption<string>[]> {
    if (!this.docTypeCache$) {
      const body = {
        filter: {
          status: 1,
          docGroup: 'QUALITY',
        },
        pagination: { page: 1, size: OPTION_PAGE_SIZE },
        sorts: [{ field: 'name', direction: 'ASC' }],
      };
      this.docTypeCache$ = this.http
        .post<QualityPageResponse<DocTypeRow>, typeof body>(null, body, apiDtnn.docType.search, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID.DOC_TYPE),
        })
        .pipe(
          map((page) =>
            (page?.content ?? [])
              .filter((row) => {
                const code = (row.code ?? '').trim().toUpperCase();
                return code && code !== 'STD' && !code.startsWith('STD_');
              })
              .map((row) => ({
                value: (row.code ?? '').trim(),
                label: (row.name ?? row.code ?? '').trim(),
              })),
          ),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.docTypeCache$;
  }

  /**
   * Duyệt cây kho, lấy node COMPARTMENT/LOT kèm tên Chi cục + Điểm kho.
   * Cây mới khai tới cấp điểm kho thì lấy luôn SITE lá, để ô chọn không rỗng trơn.
   */
  private flattenWarehouse(roots: WarehouseTreeNode[]): QualityWarehouseOption[] {
    const options: QualityWarehouseOption[] = [];

    const walk = (node: WarehouseTreeNode, branchName: string, siteName: string): void => {
      const nextBranch = node.whLevel === 'BRANCH' ? node.name : branchName;
      const nextSite = node.whLevel === 'SITE' ? node.name : siteName;
      const children = node.children ?? [];

      const isBin = node.whLevel === 'COMPARTMENT' || node.whLevel === 'LOT';
      const isLeafSite = node.whLevel === 'SITE' && !children.length;
      if (isBin || isLeafSite) {
        options.push({
          value: node.id,
          label: [nextBranch, nextSite, isBin ? node.name : ''].filter(Boolean).join(' / '),
          branchName: nextBranch,
          siteName: nextSite,
          binName: isBin ? node.name : '',
        });
      }

      for (const child of children) {
        walk(child, nextBranch, nextSite);
      }
    };

    for (const root of roots) {
      walk(root, '', '');
    }
    return options;
  }
}
