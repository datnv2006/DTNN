// [VENDORED tu base code doi tac] src/app/core/services/locale.service.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/services/locale.service.ts
import { Injectable } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { lastValueFrom } from 'rxjs';

export const LanguageEnums = {
  Vietnamese: 'vi',
  English: 'en',
};
@Injectable({
  providedIn: 'root',
})
export class LocaleService {
  private static readonly localeKey = 'locale';

  constructor(private readonly translate: TranslateService) {
    translate.use(localStorage.getItem(LocaleService.localeKey) || LanguageEnums.Vietnamese);
  }

  changeLocale(locale: string): void {
    localStorage.setItem(LocaleService.localeKey, locale);
    this.translate.use(locale);
  }

  getCurrentLocale(): string {
    return this.translate.getCurrentLang() || LanguageEnums.Vietnamese;
  }

  get(key: string): Promise<string> {
    return lastValueFrom(this.translate.get(key));
  }
}
