import { APP_BOOTSTRAP_LISTENER, type ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { provideTranslateService, TranslateLoader } from '@ngx-translate/core';
import { HttpBackend, provideHttpClient, withInterceptors } from '@angular/common/http';
import { MessageService } from 'primeng/api';
import { provideAnimations } from '@angular/platform-browser/animations';
import { CmmTypographyConfigService, provideValidationMessages } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { CustomHttpLoader } from '@core/custom-http-loader';
import { provideVietnameseFilter } from '@utils/vietnamese-filter.util';
import { AppInterceptor } from './app-interceptor';
import { ErrorEnvelopeInterceptor } from '@core/error-envelope.interceptor';
import { SilentErrorInterceptor } from '@core/silent-error.interceptor';
import { GlobalLoadingInterceptor } from '@core/global-loading.interceptor';
import { DocScreenInterceptor } from '@core/doc-screen.interceptor';
import { appInitializer } from './app-initializer';
import { routes } from './app.routes';

/**
 * Bootstrap của app DTNN — **cố ý chép cấu hình từ `src/app/app.config.ts` của đối tác**, không
 * import lại, vì `appConfig` của họ nhúng cứng `routes` của app chính.
 *
 * Những thứ DÙNG LẠI thay vì chép:
 * - `CustomHttpLoader` (`@core/*`) — nạp i18n từ `/translate/{lang}.json`. App này có bộ từ điển
 *   RIÊNG ở `projects/dtnn/public/translate/`, cùng URL nhưng khác thư mục được serve, nên không
 *   cần sửa loader.
 * - `AppInterceptor` + `appInitializer` — import bằng đường dẫn tương đối vì `src/app/` gốc không
 *   có path alias nào trỏ tới (alias chỉ có `@core`, `@components`, `@features`, `@utils`, `@layout`).
 *
 * ⚠️ Nếu đối tác đổi chữ ký `AppInterceptor` / `appInitializer` / `appConfig`, file này phải sửa
 *    theo. Đó là chi phí cố hữu của việc dùng lại hạ tầng do họ sở hữu.
 */
export const appConfig: ApplicationConfig = {
  providers: [
    MessageService,
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes, withInMemoryScrolling({ anchorScrolling: 'enabled', scrollPositionRestoration: 'enabled' })),
    // Thu tu BAT BUOC, ca 3 vi tri:
    // - GlobalLoadingInterceptor dung DAU (xa backend nhat) nen next() cua no boc tron ca nhanh
    //   refresh-token trong AppInterceptor -> loading chay lien tuc qua luot retry, bo dem khong lech.
    // - ErrorEnvelopeInterceptor dung SAU nen nam gan backend hon, catchError cua no chay TRUOC
    //   de nan body loi ve dang ma exception-handler.ts (file VENDORED) doc duoc.
    // - SilentErrorInterceptor dung SAU AppInterceptor: request co SKIP_ERROR_TOAST bi doi loi
    //   sang SilentHttpError truoc khi toi ExceptionHandler -> khong toast.
    // - DocScreenInterceptor: dang o man Quan ly van ban thi gan header X-Doc-Screen (BE bo co "chi xem" cua QD nhap hang)
    provideHttpClient(withInterceptors([GlobalLoadingInterceptor, DocScreenInterceptor, AppInterceptor, SilentErrorInterceptor, ErrorEnvelopeInterceptor])),
    provideAnimations(),
    provideTranslateService({
      loader: {
        provide: TranslateLoader,
        useClass: CustomHttpLoader,
        deps: [HttpBackend],
      },
    }),
    {
      provide: APP_BOOTSTRAP_LISTENER,
      multi: true,
      useFactory: appInitializer,
      deps: [CmmTypographyConfigService],
    },
    provideValidationMessages(),

    // Theme lấy từ core. Trước đây khối `providePrimeNG({ theme: ... })` được chép ở cả 5 app
    // (`repo-web-cdtnn`, `demo`, `dtnn`, `log`, `notify`) -> sửa 1 chỗ là 4 chỗ kia trôi.
    //
    // `cssLayer` và `darkModeSelector` nay nằm trong `CDTNN_THEME_OPTIONS` của
    // `@cdtnn-core/theme` — GỒM CẢ lời cảnh báo vì sao app bị ghì ở light mode
    // (khung app vẽ màu cứng).
    //
    // `dtnn_v1` bám Figma "Design System_CDTNN_Web" — đỏ `#db0719` (đúng mã đang bị hardcode
    // rải rác trong `projects/ui`), thang `surface` lấy dãy `slate` khớp fallback các component.
    // Preset cũ `dtnn` vẫn còn nguyên trong `PRESETS`. Người dùng đổi trong hộp thoại
    // **Cài đặt hiển thị** (menu avatar); trong code thì `CdtnnThemeService.applySettings()`.
    // `<cmm-theme-switcher>` nổi ở góc màn hình đã GỠ 23/09 — nó là công cụ soi lệch lúc
    // phát triển, không phải tính năng cho người dùng.
    provideCdtnnTheme('dtnn_v1'),
    provideVietnameseFilter(),
  ],
};
