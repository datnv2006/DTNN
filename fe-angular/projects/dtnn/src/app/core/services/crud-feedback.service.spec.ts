import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { Observable, of, Subject, throwError } from 'rxjs';
import { CrudFeedbackService } from './crud-feedback.service';

type DialogOptions = {
  submitHandler: (ref: DynamicDialogRef) => void;
  closeHandler: (ref: DynamicDialogRef) => void;
};

describe('CrudFeedbackService.confirmUpdate (PM-671: popup Sửa kẹt khi Lưu lỗi)', () => {
  let service: CrudFeedbackService;
  let options: DialogOptions;
  let closed$: Subject<boolean>;
  let ref: DynamicDialogRef;

  beforeEach(() => {
    closed$ = new Subject<boolean>();
    // Giống DynamicDialogRef thật: close(x) đẩy x ra observable openDialog trả về
    ref = { close: (v: boolean) => closed$.next(v) } as unknown as DynamicDialogRef;
    TestBed.configureTestingModule({
      providers: [
        {
          provide: CommonDialogService,
          useValue: {
            openDialog: (_c: unknown, opts: DialogOptions) => {
              options = opts;
              return closed$.asObservable();
            },
          },
        },
        { provide: ToastService, useValue: { success: jasmine.createSpy('success') } },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    service = TestBed.inject(CrudFeedbackService);
  });

  const open = (confirm$: () => Observable<unknown>) => {
    const onDone = jasmine.createSpy('onDone');
    const onCancel = jasmine.createSpy('onCancel');
    service.confirmUpdate({ confirm$, successKey: 'k', onDone, onCancel });
    return { onDone, onCancel };
  };

  it('lưu thành công: gọi onDone, KHÔNG gọi onCancel', () => {
    const { onDone, onCancel } = open(() => of({}));
    options.submitHandler(ref);
    expect(onDone).toHaveBeenCalledTimes(1);
    expect(onCancel).not.toHaveBeenCalled();
  });

  it('API lỗi (vd vượt độ dài cột): gọi onCancel để màn gọi mở khoá form', () => {
    const { onDone, onCancel } = open(() => throwError(() => new Error('ORA-12899')));
    options.submitHandler(ref);
    expect(onDone).not.toHaveBeenCalled();
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  it('bấm Quay lại ở hộp xác nhận: gọi onCancel', () => {
    const { onDone, onCancel } = open(() => of({}));
    options.closeHandler(ref);
    expect(onDone).not.toHaveBeenCalled();
    expect(onCancel).toHaveBeenCalledTimes(1);
  });
});
