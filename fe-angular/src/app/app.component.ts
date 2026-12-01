import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { LoadingService, ToastComponent } from '@cdtnn-core/ui';
import { CDTNNTypographyStyles, CdtnnThemeService } from '@cdtnn-core/theme';
import { BaseComponent } from 'primeng/basecomponent';

@Component({
  selector: 'cdtnn-root',
  imports: [RouterOutlet, ToastComponent], // import ToastService to use toast for app
  templateUrl: './app.component.html',
})
export class AppComponent extends BaseComponent {
  /** Giữ tuỳ chọn hiển thị của người dùng qua các lần tải trang — xem `restore()` dưới. */
  private readonly theme = inject(CdtnnThemeService);
  private readonly translateService = inject(TranslateService);
  readonly loadingService = inject(LoadingService);
  _componentStyle = inject(CDTNNTypographyStyles);
  isLoading = false;

  constructor() {
    super();
    this.translateService.setFallbackLang('en');
    this.translateService.use('en');

    // Khôi phục tuỳ chọn hiển thị người dùng đã lưu (giao diện · màu chủ đạo · kiểu chữ ·
    // cỡ chữ · tỉ lệ). Chưa ai vào hộp thoại Cài đặt thì localStorage rỗng và `restore()`
    // không đổi gì -> giữ nguyên preset `provideCdtnnTheme()` đặt lúc khởi động.
    this.theme.restore();
  }
}
