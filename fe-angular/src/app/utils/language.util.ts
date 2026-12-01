import { LanguageEnums } from '@core/services/locale.service';
import { TranslateService } from '@ngx-translate/core';

export class LanguageUtils {
  static toggleLanguage(translateService: TranslateService): void {
    const currentLang = translateService.getCurrentLang();
    const newLang = currentLang === LanguageEnums.English ? LanguageEnums.Vietnamese : LanguageEnums.English;
    translateService.use(newLang);
  }
}
