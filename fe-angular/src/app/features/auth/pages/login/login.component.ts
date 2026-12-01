import { ChangeDetectionStrategy, Component, inject, OnInit, PLATFORM_ID } from '@angular/core';
import { AuthService } from '../../services/auth.service';
import { isPlatformBrowser } from '@angular/common';

@Component({
  selector: 'cdtnn-login',
  imports: [],
  template: '',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly platformID = inject(PLATFORM_ID);
  ngOnInit(): void {
    this.authService.login().subscribe((res) => {
      if (!isPlatformBrowser(this.platformID)) {
        return;
      }
      window.open(res?.['redirectUrl'], '_self');
    });
  }
}
