import { APP_BOOTSTRAP_LISTENER, type ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { provideTranslateService, TranslateLoader } from '@ngx-translate/core';
import { HttpBackend, provideHttpClient, withInterceptors } from '@angular/common/http';
import { MessageService } from 'primeng/api';
import { provideAnimations } from '@angular/platform-browser/animations';
import { CmmTypographyConfigService, provideValidationMessages } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { CustomHttpLoader } from '@core/custom-http-loader';
import { AppInterceptor } from './app-interceptor';
import { GlobalLoadingInterceptor } from '@core/global-loading.interceptor';
import { ErrorEnvelopeInterceptor } from '@core/error-envelope.interceptor';
import { SilentErrorInterceptor } from '@core/silent-error.interceptor';
import { appInitializer } from './app-initializer';
import { routes } from './app.routes';

/**
 * Bootstrap của app DTNN — **cố ý chép cấu hình từ `src/app/app.config.ts` của đối tác**, không
 * import lại, vì `appConfig` của họ nhúng cứng `routes` của app chính.
 *
 * Những thứ DÙNG LẠI thay vì chép:
 * - `CustomHttpLoader` (`@core/*`) — nạp i18n từ `/translate/{lang}.json`. App này có bộ từ điển
 *   RIÊNG ở `projects/notify/public/translate/`, cùng URL nhưng khác thư mục được serve, nên không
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
    // Thu tu BAT BUOC (giong app dtnn):
    // - GlobalLoadingInterceptor dung DAU (xa backend nhat) nen next() cua no boc tron ca nhanh
    //   refresh-token trong AppInterceptor -> loading chay lien tuc qua luot retry, bo dem khong lech.
    // - ErrorEnvelopeInterceptor dung SAU nen nam gan backend hon, catchError cua no chay TRUOC
    //   de nan body loi ve dang ma exception-handler.ts (file VENDORED) doc duoc.
    // SSE (`EventSource`) khong di qua HttpClient nen khong bat loading.
    provideHttpClient(withInterceptors([GlobalLoadingInterceptor, AppInterceptor, SilentErrorInterceptor, ErrorEnvelopeInterceptor])),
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
    // Theme lấy từ core — `cssLayer` + `darkModeSelector` nằm trong `CDTNN_THEME_OPTIONS`
    // của `@cdtnn-core/theme`, kèm lời cảnh báo vì sao app bị ghì ở light mode.
    //
    // Preset mặc định của repo là `dtnn_v1` (bám Figma "Design System_CDTNN_Web", đỏ `#db0719`).
    // Phải khai TƯỜNG MINH ở từng app: `DEFAULT_PRESET` trong `@cdtnn-core/theme` vẫn là `dtnn`,
    // bỏ tham số là app này vẽ preset cũ trong khi `projects/dtnn` vẽ preset mới — không gì báo.
    // Đổi preset lúc chạy: `CdtnnThemeService.apply('dtnn' | 'dtnn_v1')`.
    provideCdtnnTheme('dtnn_v1'),
  ],
};
