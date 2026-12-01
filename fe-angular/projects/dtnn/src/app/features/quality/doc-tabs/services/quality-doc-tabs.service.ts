import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { catchError, map, type Observable, of } from 'rxjs';
import {
  QUALITY_INSPECTION_MILESTONE_DOMAIN,
  QUALITY_INSPECTION_PROFILES,
  type QualityDocTab,
  type QualityMilestoneOption,
  type QualityInspectionKindOption,
  type QualityInspectionProfileKey,
  qlclTabDomainType,
  toQualityDocTabs,
  toQualityInspectionKinds,
  toQualityMilestones,
} from '../quality-doc-tabs.const';

/** Bộ tab biên bản của 1 nhóm loại hàng, đọc từ AP_DOMAIN đang hiệu lực. Lỗi ⇒ `[]` (màn báo chưa khai). */
@Injectable()
export class QualityDocTabsService {
  private readonly http = inject(AppHttpApiService);

  tabs(groupCode: string): Observable<QualityDocTab[]> {
    const type = qlclTabDomainType(groupCode);
    return this.http
      .get<Array<{ code: string; name?: string | null; value?: string | null }>>(null, apiDtnn.apDomain.byTypeActive, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, `QLCL_TABS_${type}`),
        type,
      })
      .pipe(
        map((rows) => toQualityDocTabs(rows ?? [])),
        catchError(() => of([] as QualityDocTab[])),
      );
  }

  /**
   * Các Loại kiểm tra của bộ `profile` (Lương thực, Muối: `AP_DOMAIN INSPECTION_KIND_LT`; Vật tư - thiết bị: `INSPECTION_KIND_VT`,
   * nhãn lấy ở đó). Lỗi ⇒ vẫn đủ 5 loại với nhãn i18n dự phòng — thanh lọc bắt buộc chọn Loại kiểm tra nên không được để trống ô chọn.
   */
  inspectionKinds(profile: QualityInspectionProfileKey = 'LTM'): Observable<QualityInspectionKindOption[]> {
    const type = QUALITY_INSPECTION_PROFILES[profile].domain;
    return this.http
      .get<Array<{ code: string; name?: string | null }>>(null, apiDtnn.apDomain.byTypeActive, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, `QLCL_KINDS_${type}`),
        type,
      })
      .pipe(
        map((rows) => toQualityInspectionKinds(rows, profile)),
        catchError(() => of(toQualityInspectionKinds([], profile))),
      );
  }
  /** Mốc định kỳ Vật tư - thiết bị (`AP_DOMAIN INSPECTION_MILESTONE_VT`); lỗi ⇒ vẫn đủ 3 mốc với nhãn i18n dự phòng. */
  inspectionMilestones(): Observable<QualityMilestoneOption[]> {
    const type = QUALITY_INSPECTION_MILESTONE_DOMAIN;
    return this.http
      .get<Array<{ code: string; name?: string | null }>>(null, apiDtnn.apDomain.byTypeActive, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, `QLCL_MILESTONES_${type}`),
        type,
      })
      .pipe(
        map((rows) => toQualityMilestones(rows)),
        catchError(() => of(toQualityMilestones([]))),
      );
  }
}
