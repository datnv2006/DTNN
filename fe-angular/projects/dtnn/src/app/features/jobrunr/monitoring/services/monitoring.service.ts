import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { MONITORING_API, MONITORING_REQUEST_ID } from '../constants/monitoring.const';
import type {
  IActive,
  IAddHostRequest,
  IDashboard,
  IProcess,
  ISchedulingEntity,
} from '../dto/monitoring.dto';

@Injectable()
export class MonitoringService {
  private readonly http = inject(AppHttpApiService);

  getDashboard(): Observable<IDashboard> {
    return this.http.get<IDashboard>(null, MONITORING_API.dashboard, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.dashboard),
    });
  }

  queryJobs(payload: {
    filter: { threadId?: string; jobId?: string; jobName?: string; state?: string };
    pagination: { page: number; size: number };
    sorts?: Array<{ field: string; direction: 'ASC' | 'DESC' }>;
  }): Observable<{ content: IActive[]; totalElements: number; totalPages: number }> {
    return this.http.post<{ content: IActive[]; totalElements: number; totalPages: number }, typeof payload>(
      null,
      payload,
      MONITORING_API.queryJob,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.queryJob),
      },
    );
  }

  findRecurringJobs(threadIds: string[]): Observable<IActive[]> {
    return this.http.post<IActive[], string[]>(null, threadIds, MONITORING_API.findRecurringJobs, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.findRecurringJobs),
    });
  }

  getGroupTree(): Observable<IProcess[]> {
    return this.http.get<IProcess[]>(null, MONITORING_API.getTree, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.getTree),
    });
  }

  getAllProcess(): Observable<IProcess[]> {
    return this.http.get<IProcess[]>(null, MONITORING_API.getAllProcess, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.getAllProcess),
    });
  }

  getActiveApps(): Observable<IProcess[]> {
    return this.http.get<IProcess[]>(null, MONITORING_API.getActiveApps, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.getActiveApps),
    });
  }

  saveApp(payload: IAddHostRequest): Observable<IProcess> {
    return this.http.post<IProcess, IAddHostRequest>(null, payload, MONITORING_API.saveApp, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.saveApp),
    });
  }

  deleteJob(id: string): Observable<string> {
    return this.http.delete<string>(null, MONITORING_API.deleteJob.replace('{id}', encodeURIComponent(id)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.deleteJob),
    });
  }

  deleteAllJob(groupId: string): Observable<string> {
    return this.http.post<string, Record<string, never>>(
      null,
      {},
      MONITORING_API.deleteAllJob.replace('{id}', encodeURIComponent(groupId)),
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.deleteAllJob),
      },
    );
  }

  recurringJob(threadId: string): Observable<string> {
    return this.http.get<string>(null, MONITORING_API.recurringJob.replace('{id}', encodeURIComponent(threadId)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.recurringJob),
    });
  }

  recurringAllJob(groupId: string): Observable<string> {
    return this.http.get<string>(null, MONITORING_API.recurringAllJob.replace('{id}', encodeURIComponent(groupId)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.recurringAllJob),
    });
  }

  enqueueingJob(threadId: string): Observable<string> {
    return this.http.get<string>(null, MONITORING_API.enqueueingJob.replace('{id}', encodeURIComponent(threadId)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.enqueueingJob),
    });
  }

  enqueueingAllJob(groupId: string): Observable<string> {
    return this.http.get<string>(null, MONITORING_API.enqueueingAllJob.replace('{id}', encodeURIComponent(groupId)), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.enqueueingAllJob),
    });
  }

  schedulingJob(entity: ISchedulingEntity): Observable<string> {
    const endpoint = `${MONITORING_API.schedulingJob.replace('{id}', encodeURIComponent(entity.threadId))}?when=${encodeURIComponent(entity.when)}`;
    return this.http.get<string>(null, endpoint, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MONITORING_REQUEST_ID.schedulingJob),
    });
  }
}
