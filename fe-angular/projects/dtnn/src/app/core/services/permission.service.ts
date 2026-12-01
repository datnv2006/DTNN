import { HttpContext } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { catchError, Observable, of, tap } from 'rxjs';
import { apiDtnn } from '../api.dtnn.const';
import { AppHttpApiService } from '../http-api.service';

/** Kết quả `GET /report-functions/my`. */
interface GrantedFunctions {
  /** `true` = không giới hạn (dev/local hoặc gọi service-to-service không có JWT). */
  all: boolean;
  codes: string[];
}

const REQUEST_ID = 'PERMISSION_MY_FUNCTIONS';

/**
 * Nguồn quyền CHỨC NĂNG của người dùng hiện tại, dùng cho directive `*cdtnnHasPermission`.
 *
 * <p>Danh sách mã chức năng do hệ Quản trị người dùng tập trung cấp trong JWT; backend
 * (`report-service`) đọc claim rồi trả về qua `/report-functions/my`. Nạp MỘT lần cho cả phiên —
 * quyền chỉ đổi khi đăng nhập lại.</p>
 *
 * <p>⚠ Ẩn nút ở UI **không thay cho** kiểm quyền ở BE (§11.8). API vẫn phải chặn.</p>
 */
@Injectable({ providedIn: 'root' })
export class PermissionService {
  private readonly http = inject(AppHttpApiService);

  private readonly granted = signal<Set<string>>(new Set());
  private readonly unrestricted = signal(true);
  private readonly loaded = signal(false);

  readonly isLoaded = this.loaded.asReadonly();

  /** Nạp danh sách quyền; gọi lại nhiều lần cũng chỉ đi mạng 1 lần. */
  load(): Observable<GrantedFunctions | null> {
    if (this.loaded()) {
      return of(null);
    }
    return this.http
      .get<GrantedFunctions>(null, apiDtnn.reportFunction.my, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID),
      })
      .pipe(
        tap((res) => this.apply(res)),
        // Không lấy được quyền thì KHÔNG khoá sạch giao diện: backend vẫn là chốt chặn thật.
        catchError(() => {
          this.unrestricted.set(true);
          this.loaded.set(true);
          return of(null);
        }),
      );
  }

  /** Có quyền dùng chức năng `code` không. */
  hasPermission(code: string): boolean {
    if (!code) {
      return true;
    }
    return this.unrestricted() || this.granted().has(code);
  }

  private apply(res: GrantedFunctions | null): void {
    this.unrestricted.set(res?.all !== false);
    this.granted.set(new Set(res?.codes ?? []));
    this.loaded.set(true);
  }
}
