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
