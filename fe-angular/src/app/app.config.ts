import { APP_BOOTSTRAP_LISTENER, type ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { provideTranslateService, TranslateLoader } from '@ngx-translate/core';
import { routes } from './app.routes';
import { CustomHttpLoader } from '@core/custom-http-loader';
import { HttpBackend, provideHttpClient, withInterceptors } from '@angular/common/http';
import { AppInterceptor } from './app-interceptor';
import { appInitializer } from './app-initializer';
import { MessageService } from 'primeng/api';
import { provideAnimations } from '@angular/platform-browser/animations';
import { CmmTypographyConfigService, provideValidationMessages } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
export const appConfig: ApplicationConfig = {
  providers: [
    MessageService,
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes, withInMemoryScrolling({ anchorScrolling: 'enabled', scrollPositionRestoration: 'enabled' })),
    provideHttpClient(withInterceptors([AppInterceptor])),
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
    // ⚠️ App này TRƯỚC ĐÂY không khai `darkModeSelector` nên đang nhận mặc định `system`
    // của PrimeNG. Từ đây thôi tự bật dark theo cài đặt HĐH — chủ ý, vì khung app vẽ màu
    // cứng, bật dark là chữ tối trên nền tối.
    //
    // Preset mặc định của repo là `dtnn_v1` (bám Figma "Design System_CDTNN_Web", đỏ `#db0719`).
    // Phải khai TƯỜNG MINH ở từng app: `DEFAULT_PRESET` trong `@cdtnn-core/theme` vẫn là `dtnn`,
    // bỏ tham số là app này vẽ preset cũ trong khi `projects/dtnn` vẽ preset mới — không gì báo.
    // Đổi preset lúc chạy: `CdtnnThemeService.apply('dtnn' | 'dtnn_v1')`.
    provideCdtnnTheme('dtnn_v1'),
  ],
};
