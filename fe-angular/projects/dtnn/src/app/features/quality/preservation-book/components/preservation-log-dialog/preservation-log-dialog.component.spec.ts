import type { ComponentFixture } from '@angular/core/testing';
import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, of, throwError } from 'rxjs';
import type {
  PreservationBook,
  PreservationLog,
  PreservationLogDialogData,
  PreservationPerformerInfo,
} from '../../dto/preservation-book.dto';
import { PreservationSignDialogComponent } from '../preservation-sign-dialog/preservation-sign-dialog.component';
import { PreservationNoticeDialogComponent } from '../preservation-notice-dialog/preservation-notice-dialog.component';
import { PreservationLogDialogComponent } from './preservation-log-dialog.component';

describe('PreservationLogDialogComponent — Người thực hiện / Chức danh / ký số (bỏ template)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;
  let fixture: ComponentFixture<PreservationLogDialogComponent>;

  /** Sổ đang mở: ô thủ kho của bìa có thể còn là tên đăng nhập (sổ lập trước khi backend đổi sang Họ tên). */
  const book: PreservationBook = { id: 7, warehouseId: 40, keeper: 'thukho09' };

  function create(data: Partial<PreservationLogDialogData>): PreservationLogDialogComponent {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data: { mode: 'add', book, ...data } } },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(PreservationLogDialogComponent, { set: { template: '', imports: [] } });
    fixture = TestBed.createComponent(PreservationLogDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const performer = (info: PreservationPerformerInfo): (() => Observable<PreservationPerformerInfo>) => () => of(info);

  describe('ghi chép MỚI', () => {
    it('tự điền Họ tên + chức danh thủ kho đã nạp, thay giá trị tạm (tên đăng nhập)', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Kỹ thuật viên bảo quản' }) });

      expect(cmp.form.getRawValue().performer).toBe('Nguyễn Văn A');
      expect(cmp.form.getRawValue().performerPosition).toBe('Kỹ thuật viên bảo quản');
    });

    it('Người thực hiện và Chức danh KHÓA (readonly) — không sửa tay được', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });

      expect(cmp.form.controls.performer.disabled).toBeTrue();
      expect(cmp.form.controls.performerPosition.disabled).toBeTrue();
    });

    it('chưa nạp được (chưa có hàm / thủ kho trống / lỗi): giữ giá trị tạm theo sổ + chức danh mặc định "Thủ kho"', () => {
      const cases: Partial<PreservationLogDialogData>[] = [
        {},
        { loadPerformer: performer({ name: '  ', position: null }) },
        { loadPerformer: () => throwError(() => new Error('down')) },
      ];
      for (const data of cases) {
        TestBed.resetTestingModule();
        const cmp = create(data);

        expect(cmp.form.getRawValue().performer).toBe('thukho09');
        expect(cmp.form.getRawValue().performerPosition).toBe('qualityPreservationBook.logForm.defaultPosition');
      }
    });

    it('thủ kho có Họ tên nhưng chưa có chức vụ: giữ chức danh mặc định', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: null }) });

      expect(cmp.form.getRawValue().performer).toBe('Nguyễn Văn A');
      expect(cmp.form.getRawValue().performerPosition).toBe('qualityPreservationBook.logForm.defaultPosition');
    });
  });

  describe('ghi chép ĐÃ LƯU', () => {
    const saved: PreservationLog = {
      id: 3,
      bookId: 7,
      checkType: 'NGAY',
      logDate: '2026-10-01T08:00:00',
      performer: 'Người cũ',
      performerPosition: 'Chức danh cũ',
    };

    it('Xem/Sửa giữ nguyên người thực hiện đã ghi (không ghi đè lịch sử) và vẫn khóa', () => {
      const loader = jasmine.createSpy('loadPerformer').and.callFake(performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }));
      for (const mode of ['view', 'edit'] as const) {
        TestBed.resetTestingModule();
        const cmp = create({ mode, editData: saved, loadPerformer: loader });

        expect(cmp.form.getRawValue().performer).toBe('Người cũ');
        expect(cmp.form.getRawValue().performerPosition).toBe('Chức danh cũ');
        expect(cmp.form.controls.performer.disabled).toBeTrue();
        expect(cmp.form.controls.performerPosition.disabled).toBeTrue();
      }
      expect(loader).not.toHaveBeenCalled();
    });
  });

  describe('Ký số ghi chép (tester 16/10)', () => {
    /** Chọn Loại kiểm tra + tích Đạt mọi chỉ tiêu để qua kiểm tra nội dung trước khi ký. */
    function fillValidContent(cmp: PreservationLogDialogComponent): void {
      cmp.form.controls.checkType.setValue('NGAY');
      for (const row of cmp.rows()) {
        cmp.setPass(row, 1);
      }
    }

    it('"Ký số ngay" mở popup "Ký số ghi chép" (chế độ log), không phải PinDialog "Phê duyệt"; có PIN thì coi là đã ký', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      fillValidContent(cmp);
      dialog.openDialog.and.returnValue(of('  123456 '));

      cmp.handleSign();

      const [component, data] = dialog.openDialog.calls.mostRecent().args;
      expect(component).toBe(PreservationSignDialogComponent);
      expect(data).toEqual({ mode: 'log' });
      expect(cmp.pin()).toBe('123456');
    });

    it('đóng popup không nhập PIN: chưa ký', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      fillValidContent(cmp);
      dialog.openDialog.and.returnValue(of(null));

      cmp.handleSign();

      expect(cmp.pin()).toBeNull();
    });

    it('chưa xác định được thủ kho (Người thực hiện trống): chặn ký và chặn lưu — ô đã khóa nên phải kiểm tay', () => {
      const cmp = create({ book: { id: 7, warehouseId: 40, keeper: '' }, loadPerformer: performer({ name: null }) });
      fillValidContent(cmp);

      cmp.handleSign();
      cmp.handleSubmit();

      // Popup "Chưa thể ký số" (không mở popup PIN, không đóng modal) — So-bao-quan.md, nút Ký số ngay.
      expect(dialog.openDialog).not.toHaveBeenCalledWith(PreservationSignDialogComponent, jasmine.anything(), jasmine.anything());
      expect(dialog.openDialog).toHaveBeenCalledWith(
        PreservationNoticeDialogComponent,
        { message: 'qualityPreservationBook.logForm.performerRequired' },
        jasmine.anything(),
      );
      expect(dialogRef.close).not.toHaveBeenCalled();
    });

    it('lưu ghi chép mới: bản ghi mang Họ tên + chức danh tự điền (không phải tên đăng nhập)', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      fillValidContent(cmp);
      dialog.openDialog.and.returnValue(of('123456'));
      cmp.handleSign();

      cmp.handleSubmit();

      const result = dialogRef.close.calls.mostRecent().args[0] as { record: PreservationLog };
      expect(result.record.performer).toBe('Nguyễn Văn A');
      expect(result.record.performerPosition).toBe('Thủ kho');
      expect(result.record.pin).toBe('123456');
    });
  });

  describe('Xử lý sự cố + thanh tổng hợp (đặc tả 21/10)', () => {
    function fillValidContent(cmp: PreservationLogDialogComponent): void {
      cmp.form.controls.checkType.setValue('NGAY');
      for (const row of cmp.rows()) {
        cmp.setPass(row, 1);
      }
    }

    it('ô Có sự cố mặc định không tick; tick rồi lưu → bản ghi có sự cố, lưới hiện Đang xử lý ngay', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      expect(cmp.form.controls.hasIncident.value).toBeFalse();
      fillValidContent(cmp);
      cmp.form.controls.hasIncident.setValue(true);
      dialog.openDialog.and.returnValue(of('123456'));
      cmp.handleSign();

      cmp.handleSubmit();

      const result = dialogRef.close.calls.mostRecent().args[0] as { record: PreservationLog };
      expect(result.record.hasIncident).toBeTrue();
      expect(result.record.incidentStatus).toBe('DANG_XU_LY');
    });

    it('tick Có sự cố sau khi ký → phải ký lại (nội dung đã đổi)', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      fillValidContent(cmp);
      dialog.openDialog.and.returnValue(of('123456'));
      cmp.handleSign();
      expect(cmp.signedNow()).toBeTrue();

      cmp.form.controls.hasIncident.setValue(true);

      expect(cmp.signedNow()).toBeFalse();
    });

    it('chế độ Xem: ô Có sự cố khóa, theo dữ liệu đã lưu; file đính kèm kết quả xử lý hiện để xem', () => {
      const openIncidentFile = jasmine.createSpy('openIncidentFile');
      const file = { documentId: 9, fileId: 3, fileName: 'bien-ban.pdf' };
      const cmp = create({
        mode: 'view',
        openIncidentFile,
        editData: { id: 1, checkType: 'NGAY', hasIncident: true, incidentHandling: 'Đã xử lý', incidentFiles: [file], items: [] },
      });

      expect(cmp.form.controls.hasIncident.disabled).toBeTrue();
      expect(cmp.form.controls.hasIncident.value).toBeTrue();
      expect(cmp.incidentFiles()).toEqual([file]);
      cmp.handleOpenIncidentFile(file);
      expect(openIncidentFile).toHaveBeenCalledWith(file);
    });

    it('Sổ Vật tư - thiết bị (md 28/10): đã nhập đối tượng ở popup xử lý sự cố → ô chỉ đọc "Đối tượng có sự cố" hiện tóm tắt (KHÔNG nhập ở popup Ghi chép)', () => {
      const cmp = create({
        mode: 'view',
        editData: {
          id: 1,
          checkType: 'NGAY',
          hasIncident: true,
          incidentTarget: 'ACCESSORY',
          incidentAccessoryName: 'Túi đựng nhà bạt (PK-NB-01)',
          incidentQty: 2,
          items: [],
        },
      });

      // Dịch giả của spec trả lại khóa: có khóa "Phụ kiện: …" và khóa "— SL: …" trong tóm tắt.
      expect(cmp.incidentSummary).toContain('qualityPreservationBook.incident.summaryAccessory');
      expect(cmp.incidentSummary).toContain('qualityPreservationBook.incident.summaryQty');
      expect(cmp.form.contains('incidentTarget')).toBeFalse(); // popup Ghi chép không có ô nhập đối tượng
    });

    it('chưa nhập đối tượng (dòng chưa xử lý, hoặc sổ Lương thực / Muối): không có tóm tắt → ô bị ẩn', () => {
      expect(
        create({ mode: 'view', editData: { id: 1, checkType: 'NGAY', hasIncident: true, items: [] } }).incidentSummary,
      ).toBeNull();

      TestBed.resetTestingModule();
      expect(create({}).incidentSummary).toBeNull();
    });

    it('thanh tổng hợp: vừa vào Thêm mới → ĐANG KIỂM TRA', () => {
      const cmp = create({});
      expect(cmp.verdictSummary().verdict).toBe('CHECKING');
    });
  });

  describe('bug tester 28/10 — popup Chưa thể ký số, Xác nhận thoát, dòng thông tin chỉ tiêu', () => {
    const notice = (): unknown[] =>
      dialog.openDialog.calls.allArgs().filter(([component]) => component === PreservationNoticeDialogComponent);

    it('Ký số ngay khi chưa chọn Loại kiểm tra: popup "Vui lòng chọn Loại kiểm tra trước khi ký số." (TC_0166)', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });

      cmp.handleSign();

      expect(notice()[0]).toEqual([
        PreservationNoticeDialogComponent,
        { message: 'qualityPreservationBook.logForm.checkTypeRequired' },
        jasmine.anything(),
      ]);
    });

    it('Ký số ngay khi chỉ tiêu còn trống: popup "Đã hoàn tất X/Y — còn thiếu:" + danh sách theo nhóm kèm lý do (TC_0206)', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      cmp.form.controls.checkType.setValue('NGAY');
      const [first] = cmp.rows();
      cmp.setPass(first, 0);

      cmp.handleSign();

      const data = (notice()[0] as unknown[])[1] as { message: string; groups: { title: string; items: { reason: string }[] }[] };
      expect(data.message).toBe('qualityPreservationBook.logForm.itemsIncompleteIntro');
      const reasons = data.groups.flatMap((group) => group.items.map((item) => item.reason));
      expect(reasons).toHaveSize(cmp.rows().length);
      expect(reasons).toContain('qualityPreservationBook.logForm.problemReason');
      expect(reasons).toContain('qualityPreservationBook.logForm.problemResult');
      expect(data.groups[0].title).toBe('qualityPreservationBook.logForm.groupTitle');
    });

    it('Lưu khi chỉ tiêu Không đạt chưa có lý do: popup đếm số dòng thiếu; chưa ký: popup "Vui lòng ký số trước khi lưu"', () => {
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      cmp.form.controls.checkType.setValue('NGAY');
      cmp.setPass(cmp.rows()[0], 0);

      cmp.handleSubmit();
      expect((notice()[0] as unknown[])[1]).toEqual({ message: 'qualityPreservationBook.logForm.failReasonMissing' });

      for (const row of cmp.rows()) {
        cmp.setPass(row, 1);
      }
      cmp.handleSubmit();
      expect((notice()[1] as unknown[])[1]).toEqual({ message: 'qualityPreservationBook.logForm.signRequired' });
      expect(dialogRef.close).not.toHaveBeenCalled();
    });

    it('Hủy bỏ khi đang nhập dở: hỏi "Xác nhận thoát", không đóng ngay; chưa nhập gì thì đóng luôn (TC_0156)', () => {
      const untouched = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      untouched.handleCancel();
      expect(dialogRef.close).toHaveBeenCalledOnceWith(null);

      TestBed.resetTestingModule();
      const cmp = create({ loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }) });
      cmp.form.controls.checkType.setValue('NGAY');
      cmp.form.markAsDirty();
      cmp.setPass(cmp.rows()[0], 0);

      cmp.handleCancel();

      expect(dialogRef.close).not.toHaveBeenCalled();
      const [, data] = dialog.openDialog.calls.mostRecent().args as [unknown, { title: string; btnConfirmLabel: string }];
      expect(data.title).toBe('qualityPreservationBook.logForm.exitTitle');
      expect(data.btnConfirmLabel).toBe('qualityPreservationBook.logForm.exitLeave');
    });

    it('dòng thông tin chỉ tiêu: có sau khi nạp chỉ tiêu của danh mục, không có khi chưa chọn Loại kiểm tra', () => {
      const cmp = create({
        loadPerformer: performer({ name: 'Nguyễn Văn A', position: 'Thủ kho' }),
        loadCriteria: () =>
          of([{ criteriaId: 1, criteriaName: 'Nhiệt độ khối hạt', indicatorType: 'KY_THUAT', dataType: 'NUMBER', requirement: '≤ 32' }]),
      });
      expect(cmp.criteriaInfo()).toBe('');

      cmp.form.controls.checkType.setValue('THANG');

      expect(cmp.criteriaInfo()).toBe('qualityPreservationBook.logForm.criteriaInfo');
    });
  });
});
