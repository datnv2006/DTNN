import { isPlatformBrowser } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, PLATFORM_ID, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { AuthService } from '../../services/auth.service';
import { saveReturnUrl } from '../../return-url.store';

/**
 * Màn `/auth` — KHÔNG có form đăng nhập.
 *
 * Chưa đăng nhập thì đẩy thẳng sang Keycloak, không hiện màn trung gian. Đây là cách BCA đang
 * chạy (`apps/business/src/providers/AuthProvider.tsx`: `if (!isAuthenticated) login()`), và bên
 * đó KHÔNG có trang login nào trong toàn bộ source.
 *
 * <h2>Vì sao vẫn phải có nhánh lỗi</h2>
 * Chuyển hướng tự động mà không có điểm dừng thì một lần đổi token thất bại sẽ thành vòng lặp:
 * <pre>/auth -> Keycloak -> /auth/sso/callback -> đổi token lỗi -> /auth -> Keycloak -> ...</pre>
 * BCA đã dính đúng lỗi này và phải thêm guard `MAX_LOGIN_REDIRECTS`; bản BFF của họ thay bằng
 * cách hiện màn lỗi tĩnh khi có `?login_error=1` — "không tự điều hướng lại nên không có gì để
 * loop". Ta làm y hệt: `login-callback` thất bại thì quay về đây KÈM `?login_error=1`, và khi
 * thấy tham số đó thì component DỪNG, chờ người dùng bấm nút.
 */
@Component({
  selector: 'dtnn-login',
  imports: [CmmButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loginError()) {
      <div class="flex min-h-screen items-center justify-center p-6">
        <div class="max-w-md text-center">
          <div class="mb-4 text-4xl">⚠️</div>
          <h2 class="mb-2 text-xl font-semibold">Đăng nhập thất bại</h2>
          <p class="mb-4 text-sm text-gray-500">
            Không lấy được phiên đăng nhập. Vui lòng thử lại; nếu vẫn lỗi hãy liên hệ quản trị hệ thống.
          </p>
          <!-- cmm-button: nút thật là .p-button bên trong -> class Tailwind cũ trỏ vào đó qua [&_.p-button]
               (layer tailwind-utilities đứng sau primeng nên thắng); border/font/transition trả về như nút thuần -->
          <cmm-button
            type="button"
            class="[&_.p-button]:rounded-md [&_.p-button]:border-0 [&_.p-button]:bg-blue-600 [&_.p-button]:px-4 [&_.p-button]:py-2 [&_.p-button]:text-white [&_.p-button]:text-[length:inherit] [&_.p-button]:transition-none [&_.p-button:hover]:bg-blue-700"
            (onClick)="retry()"
          >
            Đăng nhập lại
          </cmm-button>
        </div>
      </div>
    }
  `,
})
export class LoginComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly platformId = inject(PLATFORM_ID);

  readonly loginError = signal(false);

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.has('login_error')) {
      this.loginError.set(true);
      return;
    }
    saveReturnUrl(this.route.snapshot.queryParamMap.get('returnUrl'));
    this.redirectToKeycloak();
  }

  /** Người dùng chủ động thử lại sau khi thấy màn lỗi. */
  retry(): void {
    this.loginError.set(false);
    this.redirectToKeycloak();
  }

  private redirectToKeycloak(): void {
    this.authService.login().subscribe({
      next: (res) => {
        if (!(isPlatformBrowser(this.platformId) && res?.redirectUrl)) {
          return;
        }
        window.open(res.redirectUrl, '_self');
      },
      // BE không cấp được URL (Keycloak sập, redirectUri ngoài allowlist...). Dừng ở màn lỗi
      // thay vì thử lại ngầm — thử lại ngầm chính là vòng lặp mà nhánh này sinh ra để chặn.
      error: () => this.loginError.set(true),
    });
  }
}
