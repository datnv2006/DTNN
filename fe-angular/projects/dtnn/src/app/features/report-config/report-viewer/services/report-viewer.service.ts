import { HttpContext, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { Observable } from 'rxjs';
import { ExportFormat } from '../../shared/constants/report-shared.const';
import { ReportExportHistory } from '../../export-history/dto/export-history.dto';
import { REPORT_VIEWER_REQUEST_ID } from '../constants/report-viewer.const';
import {
  OfflineExportRequest,
  ParamOptionRow,
  ReportForm,
  ReportInstance,
  ReportInstanceCreateRequest,
  ReportInstanceFileVariant,
  ReportInstancePageResponse,
} from '../dto/report-viewer.dto';

@Injectable()
export class ReportViewerService {
  private readonly http = inject(AppHttpApiService);

  /** Định nghĩa form tham số + cờ xuất của báo cáo (để dựng form động). */
  getForm(code: string): Observable<ReportForm> {
    return this.http.get<ReportForm>(null, apiDtnn.reportExport.params, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.PARAMS),
      code,
    });
  }

  /** Danh sách các bản đã lập cho một cấu hình báo cáo. */
  searchInstances(
    reportConfigId: number,
    page: number,
    pageSize: number,
    periodLabel = '',
    params: Record<string, unknown> = {},
  ): Observable<ReportInstancePageResponse> {
    const body = {
      filter: { reportConfigId, params, ...(periodLabel ? { periodLabel } : {}) },
      pagination: { page, size: pageSize },
      sorts: [{ field: 'createdAt', direction: 'DESC' }],
    };
    return this.http.post<ReportInstancePageResponse, typeof body>(
      null,
      body,
      apiDtnn.reportInstance.search,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCES),
      },
    );
  }

  /** Một bản đã lập theo id — dùng khi mở từ link thông báo (`?instanceId=`). */
  getInstance(id: number): Observable<ReportInstance> {
    return this.http.get<ReportInstance>(null, apiDtnn.reportInstance.detail, {
      // 404 = "không tìm thấy bản": facade tự báo bằng toast riêng, không để toast lỗi toàn cục bật thêm lần nữa.
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_DETAIL)
        .set(SKIP_ERROR_TOAST, true),
      id,
    });
  }

  /** Lập bản báo cáo (Dự thảo) + sinh PDF chưa ký. */
  createInstance(request: ReportInstanceCreateRequest): Observable<ReportInstance> {
    return this.http.post<ReportInstance, ReportInstanceCreateRequest>(
      null,
      request,
      apiDtnn.reportInstance.create,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_CREATE),
      },
    );
  }

  /** Gửi duyệt — backend sinh mã, đóng băng file, khởi tạo chuỗi ký. */
  submitInstance(id: number): Observable<ReportInstance> {
    return this.http.post<ReportInstance, Record<string, never>>(null, {}, apiDtnn.reportInstance.submit, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
      id,
    });
  }

  /** Ký + duyệt bước hiện tại. `pin` chỉ dùng khi cài đặt ký số thật cần mã PIN. */
  approveInstance(id: number): Observable<ReportInstance> {
    return this.http.post<ReportInstance, Record<string, never>>(null, {}, apiDtnn.reportInstance.approve, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
      id,
    });
  }

  /** Từ chối bước hiện tại — `reason` bắt buộc. */
  rejectInstance(id: number, reason: string): Observable<ReportInstance> {
    return this.http.post<ReportInstance, { reason: string }>(
      null,
      { reason },
      apiDtnn.reportInstance.reject,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
        id,
      },
    );
  }

  /** Hủy bản Đã duyệt — `reason` bắt buộc. */
  cancelInstance(id: number, reason: string): Observable<ReportInstance> {
    return this.http.post<ReportInstance, { reason: string }>(
      null,
      { reason },
      apiDtnn.reportInstance.cancel,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
        id,
      },
    );
  }

  /** Xóa bản Dự thảo. */
  deleteInstance(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportInstance.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
      id,
    });
  }

  /** Sinh lại file bản Dự thảo theo số liệu hiện tại. */
  regenerateInstance(id: number): Observable<ReportInstance> {
    return this.http.post<ReportInstance, Record<string, never>>(null, {}, apiDtnn.reportInstance.regenerate, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_ACTION),
      id,
    });
  }

  /** File PDF của bản đã lập (`unsigned` | `current`). Trả BINARY. */
  instanceFile(id: number, variant: ReportInstanceFileVariant): Observable<HttpResponse<Blob>> {
    return this.http.get<HttpResponse<Blob>>(null, apiDtnn.reportInstance.file, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_FILE),
      id,
      variant,
      responseType: 'blob',
      observe: 'response',
    });
  }

  exportInstance(id: number, format: ExportFormat): Observable<HttpResponse<Blob>> {
    return this.http.get<HttpResponse<Blob>>(null, apiDtnn.reportInstance.export, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.INSTANCE_FILE),
      id, format, responseType: 'blob', observe: 'response',
    });
  }

  /**
   * Nạp option động cho một tham số dạng chọn.
   *
   * `currentValues` là toàn bộ giá trị đang nhập trên form — nguồn API có thể phụ thuộc tham số
   * khác (cấu hình ở `REPORT_PARAMETER_CONFIG`).
   */
  refreshBy(
    code: string,
    paramCode: string,
    currentValues: Record<string, unknown>,
  ): Observable<ParamOptionRow[]> {
    return this.http.post<ParamOptionRow[], Record<string, unknown>>(
      null,
      currentValues,
      apiDtnn.reportExport.refreshBy,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.REFRESH_BY),
        code,
        paramCode,
      },
    );
  }

  /** Xem trước PDF (inline). Trả BINARY. */
  viewOnline(code: string, params: Record<string, unknown>): Observable<HttpResponse<Blob>> {
    return this.http.post<HttpResponse<Blob>, Record<string, unknown>>(
      null,
      params,
      apiDtnn.reportExport.online,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.ONLINE),
        code,
        responseType: 'blob',
        observe: 'response',
      },
    );
  }

  /** Xuất trực tiếp ra file (tải xuống ngay). Trả BINARY. */
  exportFile(
    code: string,
    format: ExportFormat,
    params: Record<string, unknown>,
  ): Observable<HttpResponse<Blob>> {
    return this.http.post<HttpResponse<Blob>, Record<string, unknown>>(
      null,
      params,
      apiDtnn.reportExport.exportFile,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.EXPORT_FILE),
        code,
        format,
        responseType: 'blob',
        observe: 'response',
      },
    );
  }

  /** Đẩy yêu cầu vào hàng đợi xuất nền; trả bản ghi lịch sử ở trạng thái chờ. */
  enqueueOffline(
    code: string,
    format: ExportFormat,
    request: OfflineExportRequest,
  ): Observable<ReportExportHistory> {
    return this.http.post<ReportExportHistory, OfflineExportRequest>(
      null,
      request,
      apiDtnn.reportExport.offline,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_VIEWER_REQUEST_ID.OFFLINE),
        code,
        format,
      },
    );
  }
}
