import { HttpContext } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, map } from 'rxjs';

export interface CurrentUser {
  fullName: string | null;
  orgUnitName: string | null;
  positionName: string | null;
  status: number | null;
  warehouseId: number | null;
  orgLevel: string | null;
}

interface CurrentUserResponse {
  fullname?: string | null;
  fullName?: string | null;
  orgUnitName?: string | null;
  positionName?: string | null;
  status?: number | null;
  warehouseId?: number | null;
  wh_level?: string | null;
}

@Injectable({ providedIn: 'root' })
export class CurrentUserService {
  private readonly http = inject(AppHttpApiService);
  readonly user = signal<CurrentUser | null>(null);

  load(): Observable<CurrentUser> {
    return this.http
      .get<CurrentUserResponse>(null, apiDtnn.auth.me, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'CURRENT_USER'),
      })
      .pipe(
        map((response): CurrentUser => {
          const user = {
            fullName: response?.fullname ?? response?.fullName ?? null,
            orgUnitName: response?.orgUnitName ?? null,
            positionName: response?.positionName ?? null,
            status: response?.status ?? null,
            warehouseId: response?.warehouseId ?? null,
            orgLevel: response?.wh_level ?? null,
          };
          this.user.set(user);
          return user;
        }),
      );
  }
}