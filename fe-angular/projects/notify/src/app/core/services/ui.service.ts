// [VENDORED tu base code doi tac] src/app/core/services/ui.service.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/services/ui.service.ts
import { Injectable } from '@angular/core';
import { BehaviorSubject, type Observable } from 'rxjs';
import { LocaleService } from './locale.service';
import { ToastMessage, ToastService } from '@cdtnn-core/ui';
@Injectable({
  providedIn: 'root',
})
export class UiService {
  private readonly asyncList: Promise<unknown>[] = [];
  private readonly blockUISubject = new BehaviorSubject<boolean>(false);

  constructor(
    private readonly toastService: ToastService,
    private readonly localeService: LocaleService,
  ) {}

  getBlockUI(): Observable<boolean> {
    return this.blockUISubject.asObservable();
  }

  async wait<T>(promise: Promise<T>): Promise<T> {
    try {
      this.asyncList.push(promise);
      this.blockUISubject.next(this.asyncList.length > 0);
      return await promise;
    } finally {
      const index = this.asyncList.indexOf(promise);
      if (index > -1) {
        this.asyncList.splice(index, 1);
      }
      this.blockUISubject.next(this.asyncList.length > 0);
    }
  }

  async toast(message: ToastMessage): Promise<void> {
    if (message.summary) {
      message.summary = await this.localeService.get(message.summary);
    }
    if (message.detail) {
      message.detail = await this.localeService.get(message.detail);
    }
    this.toastService.show(message);
  }

  async notice(message: ToastMessage): Promise<void> {
    if (!message.summary) {
      message.summary = 'message';
    }
    return this.toast(message);
  }
}
