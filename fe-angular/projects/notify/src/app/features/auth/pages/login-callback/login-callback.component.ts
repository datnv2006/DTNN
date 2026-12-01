import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TokenService } from '@core/services/token.service';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { take } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { takeReturnUrl } from '../../return-url.store';

/**
 * Màn `/auth/sso/callback` — nơi Keycloak trả trình duyệt về sau khi đăng nhập.
 *
 * Nhiệm vụ duy nhất: chuyển `code` + `state` xuống BE đổi lấy token, lưu cookie, rồi vào app.
 *
 * <h2>Vì sao KHÔNG retry</h2>
 * Bản của đối tác bọc lời gọi trong `retry({ count: 3 })`. Ở luồng này retry là có hại:
 * `code` của Keycloak dùng được đúng MỘT lần, và BE xoá bản ghi `state` khỏi Redis ngay lần đổi
 * đầu tiên (kể cả khi đổi thất bại) để chặn phát lại. Nên lần thử thứ 2 và 3 CHẮC CHẮN thất bại —
 * chỉ làm người dùng chờ thêm ~2 giây rồi vẫn ra cùng một lỗi.
 *
 * <h2>Đường thoát khi lỗi</h2>
 * Về `/auth?login_error=1` chứ không phải `/auth` trơn: `/auth` trơn sẽ tự đẩy sang Keycloak và
 * tạo vòng lặp vô hạn (xem javadoc của `LoginComponent`).
 */
@Component({
  selector: 'dtnn-login-callback',
  imports: [],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '',
})
export class LoginCallbackComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly tokenService = inject(TokenService);

  ngOnInit(): void {
    const params = this.route.snapshot.queryParamMap;
    const code = params.get('code');
    const state = params.get('state');

    // Vào thẳng URL này mà không qua Keycloak, hoặc người dùng bấm Cancel ở màn đăng nhập.
    if (!(code && state)) {
      this.goToLoginError();
      return;
    }

    this.authService
      .getTokenCallbackWithCode(code, state)
      .pipe(take(1))
      .subscribe({
        next: (res) => {
          if (!res?.access_token) {
            this.goToLoginError();
            return;
          }
          // 4 giá trị này là snake_case đúng như Keycloak trả. Đổi sang camelCase ở BE là
          // setToken() nhận undefined: cookie rỗng, hạn Invalid Date, và KHÔNG có lỗi nào hiện ra.
          this.tokenService.setToken(
            res.access_token,
            res.expires_in,
            res.refresh_token,
            res.refresh_expires_in,
          );
          this.router.navigateByUrl(takeReturnUrl());
        },
        error: () => this.goToLoginError(),
      });
  }

  private goToLoginError(): void {
    this.router.navigate([ROUTE_PATHS.AUTH], { queryParams: { login_error: 1 } });
  }
}
