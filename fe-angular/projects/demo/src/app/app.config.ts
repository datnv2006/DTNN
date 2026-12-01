import { ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { provideRouter } from '@angular/router';

import { routes } from './app.routes';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { provideAnimations } from '@angular/platform-browser/animations';
import { provideTranslateService } from '@ngx-translate/core';
import { provideHttpClient } from '@angular/common/http';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes),
    provideHttpClient(),
    provideAnimations(),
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
    provideTranslateService({
      loader: provideTranslateHttpLoader({
        prefix: '/translate/',
        suffix: '.json',
      }),
      defaultLanguage: 'en',
    }),
  ],
};
