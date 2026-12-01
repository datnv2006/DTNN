import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { HttpApiService } from '@cdtnn-core/common';
import { map, Observable } from 'rxjs';
import { WF_DRAFT_REQUEST_ID } from '../constants/process-list.const';
import {
  DocTypeOption,
  ProcessDefinitionView,
  WfDraft,
  WfDraftDetail,
  WfDraftPageResponse,
  WfDraftRequest,
  WfDraftSearchParams,
} from '../dto/process-list.dto';

/**
 * Gọi API thiết kế quy trình (`/category/api/wf-draft/**`).
 *
 * Kèm `deploy()` — nạp BPMN vào engine Flowable qua `/category/api/wf-draft/deploy`.
 */
@Injectable({
  providedIn: 'root',
})
export class ProcessListService {
  private readonly http = inject(AppHttpApiService);

  search(params: WfDraftSearchParams): Observable<WfDraftPageResponse> {
    const body = {
      filter: {
        keyword: params.keyword || undefined,
        code: params.code,
        name: params.name,
        draftStatus: params.draftStatus,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'updatedAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http.post<WfDraftPageResponse, typeof body>(null, body, apiDtnn.wfDraft.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.SEARCH),
    });
  }

  /**
   * Nạp bản thiết kế **ĐÃ LƯU** vào engine (nút **Đồng bộ**) rồi BE đặt `PUBLISHED`.
   *
   * Không gửi XML: BE đọc bản đã lưu trên MinIO, nên luồng đúng là **lưu trước, đồng bộ sau**.
   * Đừng quay lại gọi thẳng `apiDtnn.bpm.deploy` — đường đó nạp được nhưng KHÔNG cập nhật trạng
   * thái, nút Đồng bộ ở bảng danh sách sẽ không bao giờ tắt.
   */
  deploy(data: { processKey: string; originalKey?: string }): Observable<ProcessDefinitionView> {
    return this.http.post<ProcessDefinitionView, typeof data>(null, data, apiDtnn.wfDraft.deploy, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.DEPLOY),
    });
  }

  /**
   * Các process definition đã nạp vào engine — dùng để chặn đặt trùng khoá.
   *
   * Khác `getAllActive()`: bên kia đọc `WF_DRAFT` (bản thiết kế), bên này đọc engine. Một khoá có
   * thể đã nằm trong engine mà không còn bản nháp nào, nên phải hỏi đúng engine mới biết khoá đã
   * có chủ hay chưa.
   */
  definitions(): Observable<ProcessDefinitionView[]> {
    return this.http.get<ProcessDefinitionView[]>(null, apiDtnn.bpm.definitions, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.DEFINITIONS),
    });
  }

  /**
   * Loại chứng từ còn hiệu lực (`DOC_TYPE.STATUS=1`) cho ô chọn "Loại chứng từ" của designer.
   * BE không có endpoint lấy hết nên gọi search với trang lớn; danh mục cỡ vài trăm dòng.
   */
  docTypes(): Observable<DocTypeOption[]> {
    const body = {
      filter: { status: 1 },
      pagination: { page: 1, size: 1000 },
      sorts: [{ field: 'code', direction: 'ASC' }],
    };
    return this.http
      .post<{ content?: DocTypeOption[] }, typeof body>(null, body, apiDtnn.docType.search, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.DOC_TYPES),
      })
      .pipe(map((page) => (page?.content ?? []).map((d) => ({ code: d.code, name: d.name }))));
  }

  /** Danh sách gọn quy trình còn hiệu lực — không phân trang. */
  getAllActive(): Observable<WfDraft[]> {
    return this.http.get<WfDraft[]>(null, apiDtnn.wfDraft.allActive, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.ALL_ACTIVE),
    });
  }

  /** Chi tiết kèm bpmnXml — designer dùng để nạp sơ đồ. */
  getByProcessKey(processKey: string): Observable<WfDraftDetail> {
    return this.http.get<WfDraftDetail>(null, apiDtnn.wfDraft.byProcessKey, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.BY_PROCESS_KEY),
      processKey,
    });
  }

  create(data: WfDraftRequest): Observable<WfDraftDetail> {
    return this.http.post<WfDraftDetail, WfDraftRequest>(null, data, apiDtnn.wfDraft.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.CREATE),
    });
  }

  /** Lưu theo processKey — BE tạo mới nếu chưa có (upsert). Designer luôn dùng đường này. */
  save(data: WfDraftRequest): Observable<WfDraftDetail> {
    return this.http.put<WfDraftDetail, WfDraftRequest>(null, data, apiDtnn.wfDraft.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.UPDATE),
    });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.wfDraft.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, WF_DRAFT_REQUEST_ID.DELETE),
      id,
    });
  }
}
