import { type Observable, of } from 'rxjs';
import { CmmTypographyConfigService } from '@cdtnn-core/ui';

export function appInitializer(
  typographyConfig: CmmTypographyConfigService,
): Observable<unknown> | Promise<unknown> | (() => Observable<unknown> | Promise<unknown>) {
  return () => {
    // set base font size
    typographyConfig.setHeadingSizes({
      h1: '32px',
      h2: '28px',
      h3: '24px',
      h4: '20px',
      h5: '18px',
      h6: '16px',
    });

    // Set global typography config
    typographyConfig.setConfig({
      copyable: false,
      ellipsis: true,
      editable: false,
    });

    return of(true);
  };
}
