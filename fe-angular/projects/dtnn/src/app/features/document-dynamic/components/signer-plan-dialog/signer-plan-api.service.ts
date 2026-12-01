import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import type { SignerPlan } from './signer-plan.dto';

/** API riêng của popup chọn người ký (BE `DocSignerController`) — tách khỏi `PUT /{id}/submit`. */
const BASE = '/config-engine/api/business-minutes';
const API = {
  plan: `${BASE}/{id}/signer-plan`,
  save: `${BASE}/{id}/signers`,
  submitChannel: `${BASE}/{id}/submit-channel`,
};

/** `GET /{id}/submit-channel`: `extSignEndpoint` có giá trị = Gửi duyệt gửi thẳng sang QLVB (hanx 12/10). */
export interface SubmitChannel {
  extSignEndpoint: string;
  endpointName: string;
}

/** `providedIn: 'root'`: popup mở bằng `CommonDialogService` (injector gốc) — service khai ở route là popup trắng. */
@Injectable({ providedIn: 'root' })
export class SignerPlanApiService {
  private readonly http = inject(AppHttpApiService);

  plan(id: number): Observable<SignerPlan> {
    return this.http.get<SignerPlan>(null, API.plan, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOC_SIGNER_PLAN'),
      id,
    });
  }

  submitChannel(id: number): Observable<SubmitChannel> {
    return this.http.get<SubmitChannel>(null, API.submitChannel, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOC_SUBMIT_CHANNEL'),
      id,
    });
  }

  /** `stepKey → username`; để trống hoặc trùng người mặc định = bỏ chọn. */
  save(id: number, signers: Record<string, string>): Observable<SignerPlan> {
    return this.http.put<SignerPlan, Record<string, string>>(null, signers, API.save, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'SAVE_DOC_SIGNERS'),
      id,
    });
  }
}
