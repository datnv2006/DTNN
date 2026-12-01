// [VENDORED tu base code doi tac] src/app/exception-handler.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/exception-handler.ts
import { HttpErrorResponse } from '@angular/common/http';
import { type Observable, throwError } from 'rxjs';
import { UiService } from '@core/services/ui.service';

const IgnoreStatusCodes = new Set([401]);

export class ExceptionHandler {
  static handleError(error: HttpErrorResponse | Error, uiService?: UiService): Observable<never> {
    console.error('An error occurred:', error);

    if (error instanceof HttpErrorResponse && uiService) {
      const errorMessage = error.error?.message || error.message || 'An error occurred';

      if (!IgnoreStatusCodes.has(error.status)) {
        uiService.notice({
          severity: 'error',
          summary: 'Error',
          detail: errorMessage,
        });
      }
    }

    return throwError(() => error);
  }

  static handleRefreshToken<T>(operation: () => Observable<T>): Observable<T> {
    // Placeholder for refresh token logic
    // Not implemented yet: refresh token logic goes here
    return operation();
  }
}
