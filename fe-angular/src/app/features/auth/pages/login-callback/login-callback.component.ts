import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { catchError, of, retry, take, throwError } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { UiService } from '@core/services/ui.service';
import { TokenService } from '@core/services/token.service';
import { LoadingService } from '@cdtnn-core/ui';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { TranslateService } from '@ngx-translate/core';

@Component({
  selector: 'cdtnn-login-callback',
  imports: [],
  template: ' <ng-template></ng-template> ',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginCallbackComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly _authService = inject(AuthService);
  private readonly uiService = inject(UiService);
  private readonly tokenService = inject(TokenService);
  private readonly router = inject(Router);
  public readonly loadingService = inject(LoadingService);
  private readonly translateService = inject(TranslateService);

  ngOnInit(): void {
    this.route.queryParams.pipe(take(1)).subscribe((params) => {
      const code = params['code'];
      const state = params['state'];
      if (code && state) {
        this._authService
          .getTokenCallbackWithCode(code, state)
          .pipe(
            retry({
              count: 3,
              delay: (_: any, retryCount: number) => {
                console.log('___LOGIN_RETRYING___ ', retryCount);
                return of(1000);
              },
              resetOnSuccess: true,
            }),
            catchError((err) => {
              console.error('Login callback failed after 3 retries:', err);
              this.uiService.notice({
                severity: 'error',
                summary: this.translateService.instant('Thông báo'),
                detail: this.translateService.instant('LOGIN.STATUS.FAILED'),
              });
              this.router.navigateByUrl(ROUTE_PATHS.AUTH);
              return throwError(() => err);
            }),
          )
          .subscribe({
            next: (res: any) => {
              if (res) {
                this.tokenService.setToken(res.access_token, res.expires_in, res.refresh_token, res.refresh_expires_in);
                this.uiService.notice({
                  severity: this.translateService.instant('success'),
                  summary: this.translateService.instant('Notification'),
                  detail: this.translateService.instant('LOGIN.STATUS.SUCCESS'),
                });
                this.router.navigate([ROUTE_PATHS.APP_DASHBOARD]);
              }
            },
          });
      } else {
        this.router.navigateByUrl(ROUTE_PATHS.AUTH);
      }
    });
  }
}
