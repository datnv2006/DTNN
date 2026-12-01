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
