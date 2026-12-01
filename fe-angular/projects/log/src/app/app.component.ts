import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { CdtnnRequestLoadingComponent, ToastComponent } from '@cdtnn-core/ui';
import { CDTNNTypographyStyles, CdtnnThemeService } from '@cdtnn-core/theme';
import { BaseComponent } from 'primeng/basecomponent';
import { GlobalLoadingService } from '@core/services/global-loading.service';

/**
 * Root component của app DTNN.
 *
 * **Ngôn ngữ đặt TẤT ĐỊNH ở đây** — khác app của đối tác một cách có chủ ý.
 * Ở app chính có 2 chỗ tranh nhau đặt ngôn ngữ: `AppComponent` gọi `use('en')`, còn
 * `LocaleService` (providedIn root, bị tiêm gián tiếp qua `UiService`) gọi
 * `use(localStorage['locale'] || 'vi')` trong constructor. Cái nào khởi tạo sau thì thắng, nên UI
 * lúc ra tiếng Việt lúc ra tiếng Anh giữa các lần tải trang — đã quan sát được khi chạy E2E.
 *
 * App này đọc `localStorage['locale']`, mặc định **vi** (hệ thống nghiệp vụ tiếng Việt), fallback
 * **en** cho key nào chưa dịch. Đổi ngôn ngữ vẫn dùng `LocaleService.changeLocale()` như cũ.
 */
@Component({
  selector: 'log-root',
  standalone: true,
  imports: [RouterOutlet, ToastComponent, CdtnnRequestLoadingComponent],
  templateUrl: './app.component.html',
})
export class AppComponent extends BaseComponent {
  /** Giữ tuỳ chọn hiển thị của người dùng qua các lần tải trang — xem `restore()` dưới. */
  private readonly theme = inject(CdtnnThemeService);
  private readonly translateService = inject(TranslateService);
  protected readonly loading = inject(GlobalLoadingService);
  _componentStyle = inject(CDTNNTypographyStyles);

  constructor() {
    super();
    this.translateService.setFallbackLang('en');
    this.translateService.use(localStorage.getItem('locale') || 'vi');

    // Khôi phục tuỳ chọn hiển thị người dùng đã lưu (giao diện · màu chủ đạo · kiểu chữ ·
    // cỡ chữ · tỉ lệ). Chưa ai vào hộp thoại Cài đặt thì localStorage rỗng và `restore()`
    // không đổi gì -> giữ nguyên preset `provideCdtnnTheme()` đặt lúc khởi động.
    this.theme.restore();
  }
}
