// [VENDORED tu base code doi tac] src/app/core/http-api.service.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/http-api.service.ts
import { Injectable } from '@angular/core';
import { environment } from '@environment';
import { map, OperatorFunction } from 'rxjs';
import { HttpApiService, IHttpApiResponse } from '@cdtnn-core/common';
@Injectable({
  providedIn: 'root',
})
export class AppHttpApiService extends HttpApiService {
  override environment = environment;
  protected override transformerResponse<T>(): OperatorFunction<IHttpApiResponse<T>, T> {
    return map((response: IHttpApiResponse<T>) => (response?.data ? response.data : (response as unknown as T)));
  }
}
