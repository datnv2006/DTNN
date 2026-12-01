import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { apiDtnn } from '../../../core/api.dtnn.const';
import { USERS_DEFAULT_SORT, USERS_REQUEST_ID } from '../constants/users-management.const';
import type {
  KeycloakUser,
  KeycloakUserRequest,
  OrgUnitOption,
  PositionOption,
  UserPageResponse,
  UserSearchParams,
} from '../dto/users-management.dto';

const normalize = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim();
  return cleaned.length ? cleaned : undefined;
};

@Injectable({ providedIn: 'root' })
export class UsersManagementService {
  private readonly http = inject(AppHttpApiService);

  search(params: UserSearchParams): Observable<UserPageResponse> {
    const body = {
      filter: {
        keyword: normalize(params.keyword),
        username: normalize(params.username),
        email: normalize(params.email),
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || USERS_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || USERS_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<UserPageResponse, typeof body>(null, body, apiDtnn.users.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.SEARCH),
    });
  }

  getById(id: string): Observable<KeycloakUser> {
    return this.http.get<KeycloakUser>(null, apiDtnn.users.byId, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.DETAIL),
      id,
    });
  }

  create(data: KeycloakUserRequest): Observable<KeycloakUser> {
    return this.http.post<KeycloakUser, KeycloakUserRequest>(null, data, apiDtnn.users.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.CREATE),
    });
  }

  update(data: KeycloakUserRequest): Observable<KeycloakUser> {
    return this.http.put<KeycloakUser, KeycloakUserRequest>(null, data, apiDtnn.users.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.UPDATE),
    });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.users.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.DELETE),
      id,
    });
  }

  getPositions(): Observable<PositionOption[]> {
    return this.http.get<PositionOption[]>(null, apiDtnn.users.positions, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.POSITIONS),
    });
  }

  getOrgUnits(): Observable<OrgUnitOption[]> {
    return this.http.get<OrgUnitOption[]>(null, apiDtnn.users.orgUnits, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, USERS_REQUEST_ID.ORG_UNITS),
    });
  }
}
