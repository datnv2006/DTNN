import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import {
  DesignTemplatePayload,
  PositionConflictPayload,
  ReportOption,
} from '../../shared/dto/report-shared.dto';
import {
  REPORT_PARAMETER_REQUEST_ID,
  REPORT_TEMPLATE_REQUEST_ID,
} from '../constants/report-management.const';
import {
  ReportParameter,
  ReportParameterRequest,
  ReportTemplate,
  ReportTemplateRequest,
} from '../dto/report-parameter.dto';

/** Tham số + template biến thể của một báo cáo. `providedIn: 'root'` vì màn Xem/Xuất cũng dùng. */
@Injectable({ providedIn: 'root' })
export class ReportParameterService {
  private readonly http = inject(AppHttpApiService);

  // ----- Tham số -----------------------------------------------------------------------------

  listByReport(reportConfigId: number): Observable<ReportParameter[]> {
    return this.http.get<ReportParameter[]>(null, apiDtnn.reportParameter.byReport, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.BY_REPORT),
      rpId: reportConfigId,
    });
  }

  getDetail(id: number): Observable<ReportParameter> {
    return this.http.get<ReportParameter>(null, apiDtnn.reportParameter.detail, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.DETAIL),
      id,
    });
  }

  create(data: ReportParameterRequest): Observable<ReportParameter> {
    return this.http.post<ReportParameter, ReportParameterRequest>(null, data, apiDtnn.reportParameter.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.CREATE),
    });
  }

  update(data: ReportParameterRequest): Observable<ReportParameter> {
    return this.http.put<ReportParameter, ReportParameterRequest>(null, data, apiDtnn.reportParameter.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportParameter.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.DELETE),
      id,
    });
  }

  /**
   * Ô (dòng, cột) đang bị tham số khác chiếm chưa?
   *
   * Backend trả `{ conflictParamId }` với **-1 = còn trống** (không trả `null` trần, vì `null`
   * lọt qua bộ bóc envelope của `AppHttpApiService` thành cả object response).
   */
  checkPosition(data: ReportParameterRequest): Observable<PositionConflictPayload> {
    return this.http.post<PositionConflictPayload, ReportParameterRequest>(
      null,
      data,
      apiDtnn.reportParameter.checkPosition,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_PARAMETER_REQUEST_ID.CHECK_POSITION),
      },
    );
  }

  /** Danh sách tham số cùng báo cáo — dùng làm nguồn cho cấu hình "lấy giá trị tham số khác". */
  getRefreshByOptions(reportConfigId: number): Observable<ReportOption[]> {
    return this.http.get<ReportOption[]>(null, apiDtnn.reportParameter.refreshByOptions, {
      context: new HttpContext().set(
        HttpApiService.REQUEST_ID,
        REPORT_PARAMETER_REQUEST_ID.REFRESH_BY_OPTIONS,
      ),
      rpId: reportConfigId,
    });
  }

  // ----- Template biến thể -------------------------------------------------------------------

  listTemplates(reportConfigId: number): Observable<ReportTemplate[]> {
    return this.http.get<ReportTemplate[]>(null, apiDtnn.reportTemplate.byReport, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_TEMPLATE_REQUEST_ID.BY_REPORT),
      rpId: reportConfigId,
    });
  }

  /** Backend bọc trong `{ designTemplate }` — xem {@link DesignTemplatePayload}. */
  getTemplateContent(id: number): Observable<DesignTemplatePayload> {
    return this.http.get<DesignTemplatePayload>(null, apiDtnn.reportTemplate.template, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_TEMPLATE_REQUEST_ID.TEMPLATE),
      id,
    });
  }

  createTemplate(data: ReportTemplateRequest): Observable<ReportTemplate> {
    return this.http.post<ReportTemplate, ReportTemplateRequest>(null, data, apiDtnn.reportTemplate.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_TEMPLATE_REQUEST_ID.CREATE),
    });
  }

  updateTemplate(data: ReportTemplateRequest): Observable<ReportTemplate> {
    return this.http.put<ReportTemplate, ReportTemplateRequest>(null, data, apiDtnn.reportTemplate.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_TEMPLATE_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  deleteTemplate(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportTemplate.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_TEMPLATE_REQUEST_ID.DELETE),
      id,
    });
  }
}
