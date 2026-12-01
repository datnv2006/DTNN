import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable, of, tap } from 'rxjs';

import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';

import { apiDtnn } from '../../../../core/api.dtnn.const';
import { DOC_TYPE_REQUEST_ID } from '../constants/doc-type.const';
import { DocTypeConfigChangeService } from './doc-type-config-change.service';

import {
  DocType,
  DocTypeConfigRequest,
  DocTypeCopyConfigRequest,
  DocTypePageResponse,
  DocTypeRequest,
  DocTypeSearchParams,
} from '../dto/doc-type.dto';

@Injectable({
  providedIn: 'root',
})
export class DocTypeService {

  private readonly http = inject(AppHttpApiService);
  private readonly configChange = inject(DocTypeConfigChangeService);
  private readonly docTypeCache = new Map<string, DocType>();
  private cachedTreeDocTypes: DocType[] | null = null;


  // ============================================================
  // SEARCH
  // ============================================================

  search(
    params: DocTypeSearchParams,
  ): Observable<DocTypePageResponse> {

    const body = {

      filter: {

        // Tìm kiếm nhanh theo mã hoặc tên
        ...(params.keyword
          ? {
              keyword: params.keyword,
            }
          : {}),

        // Lọc theo mã
        ...(params.code
          ? {
              code: params.code,
            }
          : {}),

        // Lọc theo tên
        ...(params.name
          ? {
              name: params.name,
            }
          : {}),

        // Lọc theo trạng thái
        // Không truyền status nếu không chọn filter.
        // Như vậy API có thể trả cả status = 1 và status = 0.
        ...(params.status !== null &&
        params.status !== undefined
          ? {
              status: params.status,
            }
          : {}),

        ...(params.stockEffect
          ? {
              stockEffect: params.stockEffect,
            }
          : {}),
      },

      pagination: {
        page: params.page,
        size: params.pageSize,
      },

      sorts: [
        {
          field: params.sortField || 'createdAt',

          direction: (
            params.sortDirection || 'DESC'
          ).toUpperCase(),
        },
      ],
    };

    return this.http.post<
      DocTypePageResponse,
      typeof body
    >(
      null,
      body,
      apiDtnn.docType.search,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.SEARCH,
        ),
      },
    );
  }


  // ============================================================
  // CHECK CODE EXISTS
  // ============================================================

  /**
   * Kiểm tra mã chứng từ đã tồn tại trong DB hay chưa.
   *
   * QUAN TRỌNG:
   * - Không truyền status.
   * - Vì vậy sẽ kiểm tra cả:
   *      status = 1
   *      status = 0
   *
   * Chỉ gọi method này khi user bấm Lưu.
   */
  checkCodeExists(
    code: string,
  ): Observable<DocTypePageResponse> {

    const body = {

      filter: {
        code: code.trim().toUpperCase(),
      },

      pagination: {
        page: 0,
        size: 1,
      },

      sorts: [
        {
          field: 'createdAt',
          direction: 'DESC',
        },
      ],
    };

    return this.http.post<
      DocTypePageResponse,
      typeof body
    >(
      null,
      body,
      apiDtnn.docType.search,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.SEARCH,
        ),
      },
    );
  }


  // ============================================================
  // GET BY ID — chi tiết đầy đủ (kèm sections/fields/grids/rules/lookups/templateFields/listCols)
  // ============================================================

  getById(id: number): Observable<DocType> {
    return this.http.get<DocType>(null, apiDtnn.docType.byId, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.BY_ID),
      id,
    });
  }

  // ============================================================
  // COPY CONFIG — chép phần cấu hình sang chứng từ ĐÃ CÓ, không tạo chứng từ mới
  // ============================================================

  /** Chứng từ làm được ĐÍCH nhân bản: Hiệu lực, khác chứng từ gốc, chưa có cấu hình. */
  getCopyTargets(sourceCode: string): Observable<DocType[]> {
    return this.http.get<DocType[]>(null, apiDtnn.docType.copyTargets.replace('{code}', encodeURIComponent(sourceCode)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.COPY_TARGETS),
    });
  }

  copyConfig(sourceCode: string, targetCode: string): Observable<DocType> {
    return this.http
      .post<DocType, DocTypeCopyConfigRequest>(null, { sourceCode, targetCode }, apiDtnn.docType.copyConfig, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.COPY),
      })
      .pipe(tap((res) => this.configChange.notify(res?.code ?? targetCode)));
  }

  // ============================================================
  // REFRESH CACHE
  // ============================================================

  refreshCache(): Observable<void> {
    return this.http.put<void, undefined>(null, undefined, apiDtnn.docType.refreshCache, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.REFRESH_CACHE),
    });
  }

  // ============================================================
  // GET BY CODE (CACHED)
  // ============================================================

  getCachedDocType(code: string): DocType | undefined {
    if (this.docTypeCache.has(code)) {
      return this.docTypeCache.get(code);
    }
    if (typeof window !== 'undefined' && window.sessionStorage) {
      try {
        const stored = sessionStorage.getItem('DTNN_DOC_TYPE_' + code);
        if (stored) {
          const parsed = JSON.parse(stored);
          if (parsed?.code === code) {
            this.docTypeCache.set(code, parsed);
            return parsed;
          }
        }
      } catch (_) {
        // bỏ qua: cache sessionStorage hỏng/không đọc được thì coi như chưa có cache
      }
    }
    return undefined;
  }

  getDocTypeByCode(
    code: string,
    recordId?: number | string | null,
    forceRefresh = false
  ): Observable<DocType> {
    const cacheKey = recordId ? `${code}_id_${recordId}` : code;
    const cached = this.getCachedDocType(cacheKey);
    if (!forceRefresh && cached) {
      return of(cached);
    }

    let url = apiDtnn.docType.byCode.replace('{code}', code);
    if (recordId !== null && recordId !== undefined && recordId !== '') {
      url += `?id=${encodeURIComponent(recordId)}`;
    }

    return this.http
      .get<DocType>(null, url, {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          'GET_DOC_TYPE_BY_CODE'
        ),
      })
      .pipe(
        tap((res) => {
          if (res) {
            this.docTypeCache.set(cacheKey, res);
            try {
              sessionStorage.setItem('DTNN_DOC_TYPE_' + cacheKey, JSON.stringify(res));
            } catch (_) {}
          }
        })
      );
  }

  getTreeDocTypes(forceRefresh = false): Observable<DocType[]> {
    if (!forceRefresh && this.cachedTreeDocTypes && this.cachedTreeDocTypes.length > 0) {
      return of(this.cachedTreeDocTypes);
    }

    // Đọc ngay từ sessionStorage để hiển thị tức thì 0ms khi chuyển trang hoặc refresh
    if (!forceRefresh && typeof window !== 'undefined' && window.sessionStorage) {
      try {
        const stored = sessionStorage.getItem('DTNN_TREE_DOC_TYPES');
        if (stored) {
          const parsed = JSON.parse(stored);
          if (Array.isArray(parsed) && parsed.length > 0) {
            this.cachedTreeDocTypes = parsed;
            return of(parsed);
          }
        }
      } catch (_) {
        // bỏ qua: cache sessionStorage hỏng/không đọc được thì coi như chưa có cache
      }
    }

    // Gọi API lite /doc-type/tree (không kèm 5 câu COUNT query dư thừa của search)
    return this.http
      .get<DocType[]>(null, apiDtnn.docType.tree, {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.TREE,
        ),
      })
      .pipe(
        map((res: any) => (Array.isArray(res) ? res : res?.content || [])),
        tap((items) => {
          if (items && items.length > 0) {
            this.cachedTreeDocTypes = items;
            try {
              sessionStorage.setItem('DTNN_TREE_DOC_TYPES', JSON.stringify(items));
            } catch (_) {}
          }
        })
      );
  }

  clearDocTypeCache(code?: string): void {
    if (code) {
      this.docTypeCache.delete(code);
      try {
        sessionStorage.removeItem('DTNN_DOC_TYPE_' + code);
      } catch (_) {}
    } else {
      this.docTypeCache.clear();
      this.cachedTreeDocTypes = null;
      try {
        sessionStorage.removeItem('DTNN_TREE_DOC_TYPES');
      } catch (_) {}
    }
  }

  // ============================================================
  // CREATE
  // ============================================================

  create(
    data: DocTypeRequest,
  ): Observable<DocType> {

    return this.http.post<
      DocType,
      DocTypeRequest
    >(
      null,
      data,
      apiDtnn.docType.create,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.CREATE,
        ),
      },
    ).pipe(tap((res) => this.configChange.notify(res?.code ?? data.code)));
  }


  // ============================================================
  // UPDATE
  // ============================================================

  update(
    data: DocTypeRequest,
  ): Observable<DocType> {

    return this.http.put<
      DocType,
      DocTypeRequest
    >(
      null,
      data,
      apiDtnn.docType.update,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.UPDATE,
        ),
      },
    ).pipe(tap((res) => this.configChange.notify(res?.code ?? data.code)));
  }

  /** Quét các placeholder `${...}` trong tệp mẫu .docx trên MinIO — tab Mẫu in, nút "Quét placeholder". */
  scanTemplatePlaceholders(templatePath: string): Observable<string[]> {
    return this.http.post<string[], { templatePath: string }>(null, { templatePath }, apiDtnn.docTemplate.placeholders, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.SCAN_TEMPLATE),
    });
  }

  /**
   * Lưu PHẦN CẤU HÌNH (màn Hệ thống › Cấu hình chứng từ). Khác `update`: thông tin chung chỉ đọc —
   * backend chặn request mang Mã/Tên/Nguyên tắc sinh số/Mô tả/Trạng thái khác giá trị hiện có.
   */
  updateConfig(data: DocTypeConfigRequest): Observable<DocType> {
    return this.http
      .put<DocType, DocTypeConfigRequest>(null, data, apiDtnn.docType.updateConfig, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_TYPE_REQUEST_ID.UPDATE_CONFIG),
      })
      .pipe(tap((res) => this.configChange.notify(res?.code)));
  }


  // ============================================================
  // DELETE - SOFT DELETE
  // ============================================================

  /**
   * FE gọi API DELETE.
   *
   * Backend xử lý:
   *
   *     status: 1 -> 0
   *
   * KHÔNG được xóa record khỏi DB.
   */
  delete(
    id: number,
  ): Observable<void> {

    return this.http.delete<void>(
      null,
      apiDtnn.docType.delete,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.DELETE,
        ),

        id,
      },
    );
  }


  // ============================================================
  // EXPORT EXCEL
  // ============================================================

 exportExcel(
  params: DocTypeSearchParams,
): Observable<Blob> {

  const body = {

    filter: {

      ...(params.keyword
        ? {
            keyword: params.keyword,
          }
        : {}),

      ...(params.code
        ? {
            code: params.code,
          }
        : {}),

      ...(params.name
        ? {
            name: params.name,
          }
        : {}),

      ...(params.status !== null &&
      params.status !== undefined
        ? {
            status: params.status,
          }
        : {}),
    },

    pagination: {
      page: 0,
      size: 100000,
    },

    sorts: [
      {
        field: params.sortField || 'createdAt',

        direction: (
          params.sortDirection || 'DESC'
        ).toUpperCase(),
      },
    ],
  };

  return this.http.post<Blob, typeof body>(
    null,
    body,
    apiDtnn.docType.exportExcel,
    {
       responseType: 'blob',
      context: new HttpContext().set(
        HttpApiService.REQUEST_ID,
        DOC_TYPE_REQUEST_ID.EXPORT_EXCEL,
      ),
    },
  );
}


  // ============================================================
  // IMPORT EXCEL
  // ============================================================

  importExcel(
    file: File,
  ): Observable<unknown> {

    const formData = new FormData();

    formData.append(
      'file',
      file,
    );

    return this.http.post(
      null,
      formData,
      apiDtnn.docType.importExcel,
      {
        context: new HttpContext().set(
          HttpApiService.REQUEST_ID,
          DOC_TYPE_REQUEST_ID.IMPORT_EXCEL,
        ),
      },
    );
  }
activeApDomains(
  type: string,
): Observable<any> {

  const body = {

    filter: {
      type: type,
      status: 1  
    },

    pagination: {
      page: 0,
      size: 1000,
    },
  };

  return this.http.post<any, typeof body>(
    null,
    body,
    apiDtnn.apDomain.search,
    {
      context: new HttpContext().set(
        HttpApiService.REQUEST_ID,
        DOC_TYPE_REQUEST_ID.GET_ACTIVE_AP_DOMAINS,
      ),
    },
  );
}

downloadTemplate(): Observable<Blob> {
  return this.http.get<Blob>(
    null,
    apiDtnn.docType.downloadTemplate,
    {
      responseType: 'blob',
      context: new HttpContext().set(
        HttpApiService.REQUEST_ID,
        DOC_TYPE_REQUEST_ID.DOWNLOAD_TEMPLATE,
      ),
    },
  );
}
}
