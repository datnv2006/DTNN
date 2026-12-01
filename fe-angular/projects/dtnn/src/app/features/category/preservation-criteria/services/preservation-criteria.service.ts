import { HttpClient, HttpContext, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { formatDate } from '@utils/format-date';
import { map, Observable } from 'rxjs';
import { PRESERVATION_CRITERIA_REQUEST_ID, PRESERVATION_CRITERIA_TIE_BREAK_SORT } from '../constants/preservation-criteria.const';
import type { GoodsCategoryTreeNode } from '../../goods/dto/goods.dto';
import {
  PreservationCriteria,
  PreservationCriteriaApiItem,
  PreservationCriteriaApiPageResponse,
  PreservationCriteriaApiRequest,
  PreservationCriteriaPageResponse,
  PreservationCriteriaRequest,
  PreservationCriteriaSearchParams,
  PreservationCriteriaValue,
} from '../dto/preservation-criteria.dto';

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/** Ô nhiều dòng (Mô tả): chỉ cắt khoảng trắng hai đầu, GIỮ dấu xuống dòng giữa nội dung. */
const normalizeMultiline = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim();
  return cleaned.length ? cleaned : undefined;
};

const normalizeKey = (value?: string | null): string => (value ?? '').trim().replace(/\s+/g, ' ');

const normalizeGiaTri = (rows?: PreservationCriteriaValue[] | null): PreservationCriteriaValue[] =>
  (rows ?? [])
    .map((row, index) => ({
      ...row,
      maGiaTri: normalizeKey(row.maGiaTri),
      giaTri: normalizeKey(row.giaTri),
      sortOrder: row.sortOrder ?? index + 1,
    }))
    .filter((row) => row.maGiaTri || row.giaTri);

/** Map dataType từ BE (chữ hoa chuẩn hoá) sang value của dropdown FE */
const mapDataType = (dataType?: string | null): string => {
  const norm = (dataType ?? '').toUpperCase().trim();
  switch (norm) {
    case 'NUMBER': case 'SO': case 'SỐ': return 'So';
    case 'TEXT': case 'CHU': case 'CHUỖI': case 'STRING': return 'Chu';
    case 'DATE': case 'NGAY': case 'NGÀY': return 'Ngay';
    case 'BOOL': case 'BOOLEAN': case 'CÓ/KHÔNG': case 'CO/KHONG': return 'Bool';
    case 'DROPDOWN': return 'Dropdown';
    case 'MULTISELECT': return 'Multiselect';
    case 'CHECKLIST': return 'Checklist';
    default: return dataType ?? '';
  }
};

/** Backend (EN) -> FE (VI) — alias cùng cơ chế với goods-attribute.service.ts#normalizeItem */
const normalizeItem = (item: PreservationCriteriaApiItem): PreservationCriteria => ({
  id: item.id,
  maChiTieu: item.criteriaCode,
  tenChiTieu: item.criteriaName,
  loaiHang: item.goodsClassName,
  tenHang: item.goodsName,
  goodsCategoryId: item.goodsCategoryId,
  goodsId: item.goodsId,
  loaiChiTieu: item.indicatorType,
  tenLoaiChiTieu: item.indicatorTypeName,
  loaiKiemTra: item.checkType,
  tenLoaiKiemTra: item.checkTypeName,
  qcvnTcvn: item.regulationName,
  regulationTypeId: item.regulationTypeId,
  kieuDuLieu: mapDataType(item.dataType),
  donViDo: item.measureUnit,
  moTa: item.description,
  batBuoc: item.isRequired === 1,
  chiTieuHeThong: item.isSystem === 1,
  trangThaiHl: item.status,
  giaTri: (item.values ?? []).map((v) => ({
    id: v.id,
    maGiaTri: v.valueCode,
    giaTri: v.valueLabel,
    sortOrder: v.sortOrder,
  })),
  ngayCapNhat: item.updatedAt ? formatDate(item.updatedAt, true) : undefined,
  nguoiCapNhat: item.updatedBy,
});

/** FE (VI) -> Backend (EN) request body */
const toApiPayload = (data: PreservationCriteriaRequest): PreservationCriteriaApiRequest => ({
  id: data.id,
  criteriaCode: normalizeKey(data.maChiTieu),
  criteriaName: normalizeText(data.tenChiTieu) ?? '',
  goodsCategoryId: data.goodsCategoryId,
  goodsId: data.goodsId,
  goodsClassName: normalizeText(data.loaiHang),
  goodsName: normalizeText(data.tenHang),
  indicatorType: normalizeKey(data.loaiChiTieu) || undefined,
  checkType: normalizeKey(data.loaiKiemTra) || undefined,
  dataType: data.kieuDuLieu,
  measureUnit: normalizeText(data.donViDo),
  description: normalizeMultiline(data.moTa),
  isRequired: data.batBuoc ? 1 : 0,
  isSystem: data.chiTieuHeThong ? 1 : 0,
  status: data.trangThaiHl,
  values: normalizeGiaTri(data.giaTri).map((v, index) => ({
    valueCode: v.maGiaTri,
    valueLabel: v.giaTri,
    sortOrder: v.sortOrder ?? index + 1,
  })),
});

@Injectable({
  providedIn: 'root',
})
export class PreservationCriteriaService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);

  search(params: PreservationCriteriaSearchParams): Observable<PreservationCriteriaPageResponse> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        goodsClassName: normalizeText(params.loaiHang),
        goodsName: normalizeText(params.tenHang),
        indicatorType: normalizeText(params.loaiChiTieu),
        checkType: normalizeText(params.loaiKiemTra),
        dataType: normalizeText(params.kieuDuLieu),
        status: params.trangThaiHl,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        { field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() },
        { field: PRESERVATION_CRITERIA_TIE_BREAK_SORT.field, direction: PRESERVATION_CRITERIA_TIE_BREAK_SORT.direction },
      ],
    };
    return this.http
      .post<PreservationCriteriaApiPageResponse, typeof body>(null, body, apiDtnn.preservationCriteria.search, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.SEARCH),
      })
      .pipe(
        map((res) => ({
          content: (res.content ?? []).map(normalizeItem),
          totalElements: res.totalElements,
          totalPages: res.totalPages,
          pageSize: res.pageSize,
        })),
      );
  }

  create(data: PreservationCriteriaRequest): Observable<PreservationCriteria> {
    return this.http
      .post<PreservationCriteriaApiItem, PreservationCriteriaApiRequest>(null, toApiPayload(data), apiDtnn.preservationCriteria.create, {
        // Form tự hiện lỗi (mã trùng ⇒ popup) nên tắt toast lỗi toàn cục
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.CREATE).set(SKIP_ERROR_TOAST, true),
      })
      .pipe(map(normalizeItem));
  }

  update(data: PreservationCriteriaRequest): Observable<PreservationCriteria> {
    return this.http
      .put<PreservationCriteriaApiItem, PreservationCriteriaApiRequest>(null, toApiPayload(data), apiDtnn.preservationCriteria.update, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.UPDATE).set(SKIP_ERROR_TOAST, true),
      })
      .pipe(map(normalizeItem));
  }

  /** Xóa mềm: trangThaiHl = 0 - Hết hiệu lực */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.preservationCriteria.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Danh mục dùng chung (chỉ bản ghi Hiệu lực) → option {value: mã, label: tên} cho dropdown Loại chỉ tiêu / Loại kiểm tra. */
  getDomainOptions(type: string): Observable<{ value: string; label: string }[]> {
    return this.http
      .get<Array<{ code: string; name: string }>>(null, apiDtnn.apDomain.byTypeActive, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.DOMAIN_OPTIONS),
        type,
      })
      .pipe(map((rows) => (rows ?? []).map((d) => ({ value: d.code, label: d.name || d.code }))));
  }

  /** QCVN/TCVN của mặt hàng (theo tên) — để ô QCVN/TCVN tự điền ngay khi chọn Tên hàng. */
  getRegulationPreview(goodsName: string): Observable<{ regulationTypeId?: number; regulationName?: string }> {
    return this.http.get<{ regulationTypeId?: number; regulationName?: string }>(null, apiDtnn.preservationCriteria.regulationPreview, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.REGULATION_PREVIEW),
      // Query phải đi qua `params` của HttpClient; khóa trần (`goodsName`) chỉ dùng thay `{key}` trong URL nên bị bỏ ⇒ BE nhận request rỗng
      params: { goodsName },
    });
  }

  /** Lấy danh sách DISTINCT loại hàng để làm dropdown "Loại hàng" */
  getLoaiHangOptions(): Observable<string[]> {
    return this.http.get<string[]>(null, apiDtnn.goodsCategory.activeClasses, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

  /**
   * Lấy danh sách "Tên hàng" từ bảng GOODS (Danh mục hàng hóa DTQG)
   */
  getTenHangOptions(goodsCategoryId?: number | null, goodsClassName?: string | null): Observable<string[]> {
    const params: string[] = [];
    if (goodsCategoryId != null) {
      params.push(`goodsCategoryId=${encodeURIComponent(goodsCategoryId)}`);
    }
    if (goodsClassName != null && goodsClassName.trim() !== '') {
      params.push(`goodsClassName=${encodeURIComponent(goodsClassName.trim())}`);
    }
    const query = params.length > 0 ? `?${params.join('&')}` : '';
    const url = `${apiDtnn.goods.activeNames}${query}`;
    return this.http.get<string[]>(null, url, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

  /**
   * Lấy cây hàng hóa để map giữa Loại hàng và Tên hàng
   */
  getGoodsTree(): Observable<GoodsCategoryTreeNode[]> {
    return this.http.get<GoodsCategoryTreeNode[]>(null, apiDtnn.goods.getTree, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

  /**
   * Import danh sách chỉ tiêu từ file Excel
   */
  importFromExcel(file: File): Observable<HttpResponse<Blob>> {
    const formData = new FormData();
    formData.append('file', file);

    return this.httpClient.post(
      apiDtnn.preservationCriteria.import,
      formData,
      {
        // Dialog nhập file tự hiện toast lỗi (1 thông báo) — tắt toast toàn cục để không báo trùng.
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.IMPORT).set(SKIP_ERROR_TOAST, true),
        responseType: 'blob',
        observe: 'response'
      }
    );
  }

  /**
   * Tải file template Excel để import
   */
  downloadImportTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.preservationCriteria.importTemplate, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.EXPORT_TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Xuất danh sách chỉ tiêu ra file Excel. Trả BINARY nên phải `responseType: 'blob'` +
   * `observe: 'response'` để đọc header `Content-Disposition` lấy đúng tên file backend đặt
   * (xem `shared/services/file-download.util.ts`).
   */
  exportToExcel(params: PreservationCriteriaSearchParams): Observable<HttpResponse<Blob>> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        goodsClassName: normalizeText(params.loaiHang),
        goodsName: normalizeText(params.tenHang),
        indicatorType: normalizeText(params.loaiChiTieu),
        checkType: normalizeText(params.loaiKiemTra),
        dataType: normalizeText(params.kieuDuLieu),
        status: params.trangThaiHl,
      },
    };

    return this.http.post<HttpResponse<Blob>, typeof body>(null, body, apiDtnn.preservationCriteria.export, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_CRITERIA_REQUEST_ID.EXPORT),
      responseType: 'blob',
      observe: 'response',
    });
  }
}
