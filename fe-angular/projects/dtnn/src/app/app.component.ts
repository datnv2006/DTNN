import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { CdtnnRequestLoadingComponent, ToastComponent } from '@cdtnn-core/ui';
import { CdtnnThemeService, CDTNNTypographyStyles } from '@cdtnn-core/theme';
import { BaseComponent } from 'primeng/basecomponent';
import { PrimeNG } from 'primeng/config';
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
  selector: 'dtnn-root',
  standalone: true,
  imports: [RouterOutlet, ToastComponent, CdtnnRequestLoadingComponent],
  templateUrl: './app.component.html',
})
export class AppComponent extends BaseComponent {
  private readonly translateService = inject(TranslateService);
  private readonly theme = inject(CdtnnThemeService);
  private readonly primeng = inject(PrimeNG);
  protected readonly loading = inject(GlobalLoadingService);
  _componentStyle = inject(CDTNNTypographyStyles);

  constructor() {
    super();
    this.translateService.setFallbackLang('en');
    this.translateService.use(localStorage.getItem('locale') || 'vi');
    // Câu mặc định của ô chọn / bảng PrimeNG ("No results found"…) theo ngôn ngữ giao diện.
    this.applyPrimeNgTexts(this.translateService.getCurrentLang());
    this.translateService.onLangChange.subscribe(({ lang }) => this.applyPrimeNgTexts(lang));

    // Khôi phục tuỳ chọn hiển thị người dùng đã lưu (giao diện · màu chủ đạo · kiểu chữ ·
    // cỡ chữ · tỉ lệ). Chưa ai vào hộp thoại Cài đặt thì localStorage rỗng và `restore()`
    // không đổi gì -> giữ nguyên preset `provideCdtnnTheme()` đặt lúc khởi động ('dtnn_v1').
    this.theme.restore();
  }

  private applyPrimeNgTexts(lang: string | null | undefined): void {
    this.primeng.setTranslation(
      lang === 'en'
        ? { emptyFilterMessage: 'No results found', emptyMessage: 'No available options', emptySearchMessage: 'No results found' }
        : { emptyFilterMessage: 'Không tìm thấy kết quả', emptyMessage: 'Không có dữ liệu', emptySearchMessage: 'Không tìm thấy kết quả' },
    );
  }
}
