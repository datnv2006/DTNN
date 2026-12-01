import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, Subject } from 'rxjs';
import type { SignatureTemplate, SimPage } from '../../dto/sim-sign.dto';
import { SimSignApiService } from '../../services/sim-sign-api.service';
import { SignatureTemplateDialogComponent } from './signature-template-dialog.component';

const tpl = (id: string): SignatureTemplate => ({
  id,
  name: `Mẫu ${id}`,
  code: null,
  contentType: 'image/png',
  width: 270,
  height: 58,
  isDefault: false,
  createdAt: 'x',
});
const page = (ids: string[], number: number): SimPage<SignatureTemplate> => ({
  content: ids.map(tpl),
  totalElements: 10,
  totalPages: 2,
  number,
  size: 5,
});

describe('SignatureTemplateDialogComponent — blob URL (L10)', () => {
  let api: jasmine.SpyObj<SimSignApiService>;
  let revoke: jasmine.Spy;
  let live: Set<string>;

  beforeEach(() => {
    let n = 0;
    live = new Set();
    spyOn(URL, 'createObjectURL').and.callFake(() => {
      const url = `blob:test/${++n}`;
      live.add(url);
      return url;
    });
    revoke = spyOn(URL, 'revokeObjectURL').and.callFake((url: string) => void live.delete(url));
    api = jasmine.createSpyObj<SimSignApiService>('SimSignApiService', ['templates', 'templateImage']);
    api.templates.and.callFake((p: number) => of(p === 0 ? page(['a', 'b'], 0) : page(['c'], 1)));
    api.templateImage.and.callFake(() => of(new Blob(['img'])));
    TestBed.configureTestingModule({
      providers: [
        { provide: SimSignApiService, useValue: api },
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data: { currentId: null } } },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success']) },
      ],
    });
  });

  it('lật sang trang khác ⇒ thu hồi URL của dòng không còn hiện, giữ URL dòng còn hiện', () => {
    const f = TestBed.createComponent(SignatureTemplateDialogComponent);
    f.detectChanges();
    const cmp = f.componentInstance;
    const [a, b] = [cmp.images()['a'], cmp.images()['b']];
    expect(live.size).toBe(2);
    cmp.load(1);
    expect(revoke).toHaveBeenCalledWith(a);
    expect(revoke).toHaveBeenCalledWith(b);
    expect(Object.keys(cmp.images())).toEqual(['c']);
    expect(live.size).toBe(1);
  });

  it('ảnh của dòng cũ về SAU khi đã lật trang ⇒ không giữ URL', () => {
    const late = new Subject<Blob>();
    api.templateImage.and.callFake((id: string) => (id === 'a' ? late : of(new Blob(['img']))));
    const f = TestBed.createComponent(SignatureTemplateDialogComponent);
    f.detectChanges();
    f.componentInstance.load(1);
    late.next(new Blob(['late']));
    expect(Object.keys(f.componentInstance.images())).not.toContain('a');
    expect([...live]).toHaveSize(1);
  });

  it('đóng hộp ⇒ thu hồi hết; ảnh về sau khi đóng ⇒ không tạo URL', () => {
    const late = new Subject<Blob>();
    api.templateImage.and.callFake((id: string) => (id === 'b' ? late : of(new Blob(['img']))));
    const f = TestBed.createComponent(SignatureTemplateDialogComponent);
    f.detectChanges();
    f.destroy();
    late.next(new Blob(['late']));
    expect(live.size).toBe(0);
  });
});
