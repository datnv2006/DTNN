import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import type { ExtensionDecision, ExtensionRequest, MyWorkSummary } from '../dto/my-work.dto';

@Injectable()
export class MyWorkService {
  private readonly http = inject(AppHttpApiService);

  /** Việc của người đang đăng nhập; `doneDays` để trống ⇒ BE dùng mặc định 7 ngày. */
  getSummary(doneDays?: number): Observable<MyWorkSummary> {
    return this.http.get<MyWorkSummary>(null, apiDtnn.myWork.summary, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'MY_WORK_SUMMARY'),
      params: doneDays ? { doneDays: String(doneDays) } : {},
    });
  }

  /** Đề nghị gia hạn thực hiện đang chờ mình phê duyệt (thẻ đầu nhóm Đang chờ duyệt). */
  getExtensionRequests(): Observable<ExtensionRequest[]> {
    return this.http.get<ExtensionRequest[]>(null, apiDtnn.importDoc.businessMinutes.extensionPending, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'MY_WORK_EXTENSION_REQUESTS'),
    });
  }

  /** Phê duyệt gia hạn: hạn hiệu lực lấy theo `approvedEndDate`, nhánh mở khóa ngay. */
  approveExtension(id: number, decision: ExtensionDecision): Observable<ExtensionRequest> {
    const url = apiDtnn.importDoc.businessMinutes.extensionApprove.replace('{id}', String(id));
    return this.http.post<ExtensionRequest, ExtensionDecision>(null, decision, url, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'APPROVE_EXTENSION_REQUEST'),
    });
  }

  /** Từ chối gia hạn (ý kiến bắt buộc): nhánh vẫn khóa. */
  rejectExtension(id: number, decision: ExtensionDecision): Observable<ExtensionRequest> {
    const url = apiDtnn.importDoc.businessMinutes.extensionReject.replace('{id}', String(id));
    return this.http.post<ExtensionRequest, ExtensionDecision>(null, decision, url, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'REJECT_EXTENSION_REQUEST'),
    });
  }
}
