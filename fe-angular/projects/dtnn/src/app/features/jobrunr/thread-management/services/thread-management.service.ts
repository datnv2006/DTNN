import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { THREAD_MANAGEMENT_REQUEST_ID } from '../constants/thread-management.const';
import type { ThreadGroupNode, ThreadProcess } from '../dto/thread-management.dto';

@Injectable()
export class ThreadManagementService {
  private readonly http = inject(AppHttpApiService);

  getProcesses(groupId?: string | null): Observable<ThreadProcess[]> {
    const endpoint = groupId
      ? apiDtnn.jobrunr.process.listByGroup.replace('{id}', encodeURIComponent(groupId))
      : apiDtnn.jobrunr.process.list;
    return this.http.get<ThreadProcess[]>(null, endpoint, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.processList),
    });
  }

  getActiveApps(): Observable<ThreadProcess[]> {
    return this.http.get<ThreadProcess[]>(null, apiDtnn.jobrunr.process.activeApps, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.activeApps),
    });
  }

  getGroupTree(): Observable<ThreadGroupNode[]> {
    return this.http.get<ThreadGroupNode[]>(null, apiDtnn.jobrunr.process.groupTree, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.groupTree),
    });
  }

  saveGroup(payload: ThreadProcess): Observable<ThreadGroupNode> {
    return this.http.post<ThreadGroupNode, ThreadProcess>(null, payload, apiDtnn.jobrunr.process.groupSave, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.groupSave),
    });
  }

  deleteGroup(id: string): Observable<void> {
    return this.http.post<void, Record<string, never>>(
      null,
      {},
      apiDtnn.jobrunr.process.groupDelete.replace('{id}', encodeURIComponent(id)),
      { context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.groupDelete) },
    );
  }

  createProcess(payload: ThreadProcess): Observable<ThreadProcess> {
    return this.http.post<ThreadProcess, ThreadProcess>(null, payload, apiDtnn.jobrunr.process.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.processCreate),
    });
  }

  updateProcess(payload: ThreadProcess): Observable<ThreadProcess> {
    return this.http.post<ThreadProcess, ThreadProcess>(null, payload, apiDtnn.jobrunr.process.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.processUpdate),
    });
  }

  deleteProcess(id: string): Observable<void> {
    return this.http.post<void, Record<string, never>>(
      null,
      {},
      apiDtnn.jobrunr.process.delete.replace('{id}', encodeURIComponent(id)),
      { context: new HttpContext().set(HttpApiService.REQUEST_ID, THREAD_MANAGEMENT_REQUEST_ID.processDelete) },
    );
  }
}
