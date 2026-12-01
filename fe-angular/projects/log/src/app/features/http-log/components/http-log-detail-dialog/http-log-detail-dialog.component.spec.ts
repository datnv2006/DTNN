import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { HttpLogDetail } from '../../dto/http-log.dto';
import { HttpLogDetailDialogComponent } from './http-log-detail-dialog.component';

/**
 * Bám lỗi tester #4 (13/10/2026): popup hiện mã thô `SERVER`/`CLIENT` trong khi lưới hiện
 * "Gọi vào"/"Gọi ra" — popup phải dùng CÙNG nhãn với lưới.
 */
describe('HttpLogDetailDialogComponent', () => {
  const create = (origin: string): HTMLElement => {
    TestBed.configureTestingModule({
      imports: [HttpLogDetailDialogComponent, TranslateModule.forRoot()],
      providers: [
        { provide: DynamicDialogConfig, useValue: { data: { detail: { id: 'x', origin } as HttpLogDetail } } },
        { provide: DynamicDialogRef, useValue: { close: jasmine.createSpy('close') } },
      ],
    });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('vi', { httpLog: { origin: { server: 'Gọi vào', client: 'Gọi ra' } } });
    translate.use('vi');
    const fixture = TestBed.createComponent(HttpLogDetailDialogComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('CLIENT hiện "Gọi ra", không hiện mã thô', () => {
    const text = create('CLIENT').textContent ?? '';
    expect(text).toContain('Gọi ra');
    expect(text).not.toContain('CLIENT');
  });

  it('SERVER hiện "Gọi vào"', () => {
    expect(create('SERVER').textContent).toContain('Gọi vào');
  });
});
