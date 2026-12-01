import { HttpContext, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { Observable } from 'rxjs';
import { PageableParams } from '../../../shared/dto/report-shared.dto';
import { PERIOD_TYPE_YEAR, QUALITY_REPORT_REQUEST_ID, REPORT_PARAM } from '../constants/rice-receipt.const';
import {
  CreateCheckResult,
  QualityReportPageResponse,
  QualityReportRow,
  QualityReportUnit,
  ReportCriteria,
  ReportSource,
} from '../dto/rice-receipt.dto';

/** Định dạng file của API xem / xuất biểu mẫu chưa lưu. */
export type PreviewFormat = 'PDF' | 'XLSX';

/** Yêu cầu xem / xuất biểu mẫu khi chưa lưu. */
export interface PreviewParams {
  reportConfigCode: string;
  criteria: ReportCriteria;
  /** Checkbox đang chọn ở màn hình chính; bỏ qua khi `forCreate`. */
  source?: ReportSource | null;
  format: PreviewFormat;
  /** `true` khi phục vụ màn hình lập: đơn vị và nguồn số liệu do backend quyết định. */
  forCreate: boolean;
}

/** Tham số biểu mẫu mà người dùng nhập. */
const reportParams = (criteria: ReportCriteria): Record<string, unknown> => ({
  [REPORT_PARAM.PERIOD_TYPE]: PERIOD_TYPE_YEAR,
  [REPORT_PARAM.YEAR]: criteria.year,
  [REPORT_PARAM.BATCH]: criteria.batch,
});

/**
 * Gọi API `/quality-report/**` của `report-service` cho màn Báo cáo chất lượng gạo nhập kho. Backend dùng một
 * bộ API cho mọi báo cáo chất lượng nên mỗi lời gọi phải kèm `reportConfigCode`.
 */
@Injectable()
export class RiceReceiptService {
  detail(id: number): Observable<QualityReportRow> {
    return this.http.get<QualityReportRow>(null, apiDtnn.qualityReport.detail, { id });
  }

  /** `pin` chỉ có khi ký số SIM tắt; SIM bật thì PIN thu ở màn "Ký số SIM" nên gửi duyệt không kèm PIN. */
  submit(id: number, pin?: string): Observable<QualityReportRow> {
    const body = pin ? { pin } : {};
    return this.http.post<QualityReportRow, typeof body>(null, body, apiDtnn.qualityReport.submit, { id });
  }

  approve(id: number, pin: string): Observable<QualityReportRow> {
    const body = { pin };
    return this.http.post<QualityReportRow, typeof body>(null, body, apiDtnn.qualityReport.approve, { id });
  }

  /** Từ chối bước đang giao cho người dùng; backend bắt buộc lý do, tối đa 500 ký tự. */
  reject(id: number, reason: string): Observable<QualityReportRow> {
    const body = { reason };
    return this.http.post<QualityReportRow, typeof body>(null, body, apiDtnn.qualityReport.reject, { id });
  }

  /** Hủy bản Đã duyệt của đơn vị cấp dưới trực tiếp; backend bắt buộc lý do, tối đa 500 ký tự. */
  cancel(id: number, reason: string): Observable<QualityReportRow> {
    const body = { reason };
    return this.http.post<QualityReportRow, typeof body>(null, body, apiDtnn.qualityReport.cancel, { id });
  }
  private readonly http = inject(AppHttpApiService);

  /**
   * Đơn vị của người đang đăng nhập (phần tử đầu) và các đơn vị con, sắp từ trên xuống — nguồn của ô
   * Đơn vị. Tài khoản chưa được gán đơn vị thì backend trả lỗi.
   */
  units(): Observable<QualityReportUnit[]> {
    return this.http.get<QualityReportUnit[]>(null, apiDtnn.qualityReport.units, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.UNITS),
    });
  }

  /** Danh sách báo cáo đã lập; `page` gửi lên đếm từ 1. */
  search(
    reportConfigCode: string,
    criteria: ReportCriteria,
    paging: PageableParams,
  ): Observable<QualityReportPageResponse> {
    const body = {
      filter: {
        reportConfigCode,
        orgId: criteria.orgId ?? undefined,
        orgLevel: criteria.orgLevel ?? undefined,
        year: criteria.year ?? undefined,
        // Đợt nhập để trống = Tất cả: không gửi thì backend không lọc theo đợt.
        batch: criteria.batch ?? undefined,
        approvalStatus: criteria.approvalStatus ?? undefined,
      },
      pagination: { page: paging.page, size: paging.pageSize },
      // Không gửi sắp xếp: backend mặc định xếp theo thời gian lập từ gần đến xa (FR-017).
      sorts: [],
    };
    return this.http.post<QualityReportPageResponse, typeof body>(null, body, apiDtnn.qualityReport.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.SEARCH),
    });
  }

  /**
   * Xem / xuất biểu mẫu theo điều kiện đang nhập, không lưu gì.
   *
   * Trả file nên phải `responseType: 'blob'` + `observe: 'response'` (đọc header lấy tên file).
   */
  preview(params: PreviewParams): Observable<HttpResponse<Blob>> {
    const body = {
      reportConfigCode: params.reportConfigCode,
      orgId: params.criteria.orgId,
      source: params.source ?? null,
      // Cấp đơn vị đang hiện: backend dùng để kiểm tra bản Đã duyệt khi check Xuất dữ liệu đã ký (BA chung).
      orgLevel: params.forCreate ? null : (params.criteria.orgLevel ?? null),
      format: params.format,
      forCreate: params.forCreate,
      params: reportParams(params.criteria),
    };
    // Lỗi kiểm tra (thiếu dữ liệu đã ký, lỗi tạo file) do màn hiện bằng hộp Thông báo, không để interceptor bật toast.
    return this.http.post<HttpResponse<Blob>, typeof body>(null, body, apiDtnn.qualityReport.preview, {
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.PREVIEW)
        .set(SKIP_ERROR_TOAST, true),
      responseType: 'blob',
      observe: 'response',
    });
  }

  /** Kiểm tra đủ điều kiện lập (trùng, cấp dưới đã duyệt) và lấy mã báo cáo dự kiến; không ghi gì. */
  checkCreate(reportConfigCode: string, criteria: ReportCriteria): Observable<CreateCheckResult> {
    const body = { reportConfigCode, params: reportParams(criteria) };
    // Lỗi trùng báo cáo / thiếu dữ liệu cấp dưới do màn hiện bằng hộp Thông báo, không để interceptor bật toast.
    return this.http.post<CreateCheckResult, typeof body>(null, body, apiDtnn.qualityReport.checkCreate, {
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.CHECK_CREATE)
        .set(SKIP_ERROR_TOAST, true),
    });
  }

  /** Lưu báo cáo ở trạng thái Dự thảo cho đơn vị của người đang đăng nhập. */
  create(reportConfigCode: string, criteria: ReportCriteria): Observable<QualityReportRow> {
    const body = { reportConfigCode, params: reportParams(criteria) };
    return this.http.post<QualityReportRow, typeof body>(null, body, apiDtnn.qualityReport.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.CREATE),
    });
  }

  /** File PDF của bản đã lưu: `variant` là `unsigned` (bản chưa ký) hoặc `current` (bản hiện hành). */
  file(id: number, variant: string): Observable<HttpResponse<Blob>> {
    // Tham số truy vấn ghép thẳng vào URL; `id` thay cho `{id}`.
    const url = `${apiDtnn.qualityReport.file}?variant=${encodeURIComponent(variant)}`;
    return this.http.get<HttpResponse<Blob>>(null, url, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.FILE),
      id,
      responseType: 'blob',
      observe: 'response',
    });
  }

  /** File Excel của bản đã lưu, dựng từ số liệu đã chụp của chính bản đó. */
  export(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get<HttpResponse<Blob>>(null, `${apiDtnn.qualityReport.export}?format=xlsx`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.EXPORT),
      id,
      responseType: 'blob',
      observe: 'response',
    });
  }

  /** Xóa bản Dự thảo; backend chỉ cho người lập xóa. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.qualityReport.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_REPORT_REQUEST_ID.DELETE),
      id,
    });
  }
}
