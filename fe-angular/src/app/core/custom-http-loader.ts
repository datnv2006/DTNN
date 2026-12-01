import { HttpBackend, HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import type { TranslateLoader, TranslationObject } from '@ngx-translate/core';
import type { Observable } from 'rxjs';

type TranslateItem = {
  rootPath: string;
  lang: string;
  suffix: string;
};

@Injectable()
export class CustomHttpLoader implements TranslateLoader {
  private readonly httpBackend = inject(HttpBackend);
  // add more languages here
  private readonly translates: TranslateItem[] = [
    {
      rootPath: '/translate/',
      lang: 'vi',
      suffix: '.json',
    },
    {
      rootPath: '/translate/',
      lang: 'en',
      suffix: '.json',
    },
  ];

  getTranslation(lang: string): Observable<TranslationObject> {
    const langConfig = this.translates.find((t) => t.lang === lang);
    if (!langConfig) {
      throw new Error(`Language ${lang} not supported`);
    }
    const url = `${langConfig.rootPath}${lang}${langConfig.suffix}`;
    console.info(url);

    return new HttpClient(this.httpBackend).get(url) as Observable<TranslationObject>;
  }
}
