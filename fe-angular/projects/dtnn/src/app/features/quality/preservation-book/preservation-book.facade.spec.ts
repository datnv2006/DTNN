import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import { DocumentPrintPreviewDialogComponent } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import type { DocumentPrintPreviewData } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import { SignerPlanDialogComponent } from '../../document-dynamic/components/signer-plan-dialog/signer-plan-dialog.component';
import { RejectDialogComponent } from '../shared/components/reject-dialog/reject-dialog.component';
import type { SimSignOutcome } from '../../sim-sign/dto/sim-sign.dto';
import { SIM_SIGN_BASE, SimSignLauncher } from '../../sim-sign/services/sim-sign-launcher.service';
import { SubmitApprovalDialogComponent } from '../shared/components/submit-approval-dialog/submit-approval-dialog.component';
import { PreservationIncidentDialogComponent } from './components/preservation-incident-dialog/preservation-incident-dialog.component';
import { PreservationLogDialogComponent } from './components/preservation-log-dialog/preservation-log-dialog.component';
import { PreservationSignDialogComponent } from './components/preservation-sign-dialog/preservation-sign-dialog.component';
import type {
  PreservationBook,
  PreservationBookRequest,
  PreservationIncidentDialogData,
  PreservationLog,
  PreservationLogDialogData,
} from './dto/preservation-book.dto';
import { PreservationBookFacade } from './preservation-book.facade';
import { PreservationBookService } from './services/preservation-book.service';
import { PreservationBookStore } from './store/preservation-book.store';

describe('PreservationBookFacade', () => {
  let facade: PreservationBookFacade;
  let store: PreservationBookStore;
  let service: jasmine.SpyObj<PreservationBookService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toastService: jasmine.SpyObj<ToastService>;
  /** `instant` là spy để kiểm tham số nội suy (vd `{ name }`) của câu thông báo. */
  let translate: { instant: jasmine.Spy };
  let simSign: jasmine.SpyObj<SimSignLauncher>;

  const draft: PreservationBook = { id: 7, bookNo: '01/2026', binName: 'Ngăn 113', approvalStatus: 'DuThao' };
  const pending: PreservationBook = { ...draft, approvalStatus: 'ChoDuyet' };
  const logRow: PreservationLog = { id: 1, bookId: 7, logDate: '2026-09-16', content: 'Thông gió' };
  const page = (rows: PreservationBook[]) => ({
    content: rows,
    totalElements: rows.length,
    totalPages: 1,
    pageSize: 10,
  });

  const fakeRef = () => jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

  /** Lấy `submitHandler` của lần mở DialogConfirm gần nhất rồi bấm xác nhận. */
  const pressConfirm = () => {
    const data = dialog.openDialog.calls.mostRecent().args[1] as {
      submitHandler: (ref: DynamicDialogRef) => void;
    };
    const ref = fakeRef();
    data.submitHandler(ref);
    return ref;
  };

  beforeEach(() => {
    service = jasmine.createSpyObj<PreservationBookService>('PreservationBookService', [
      'search',
      'getById',
      'delete',
      'logs',
      'closeBook',
      'reopenBook',
      'preview',
      'addLog',
      'criteria',
      'submit',
      'approve',
      'reject',
      'stockInfo',
      'exportList',
      'uploadApprovalDocument',
      'accessoryOptions',
      'saveIncident',
      'uploadIncidentFile',
      'render',
      'download',
    ], {
      signerSource: { plan: () => of({ steps: [], editors: [] }), save: () => of({ steps: [], editors: [] }) },
    });
    service.search.and.returnValue(of(page([draft])));
    service.logs.and.returnValue(of([logRow]));
    service.accessoryOptions.and.returnValue(of([]));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);
    translate = { instant: jasmine.createSpy('instant').and.callFake((key: string) => key) };
    // Ký số SIM tắt ⇒ luồng PIN cũ (các ca bên dưới); ca ký SIM đổi giá trị trả về của `simSign.sign`.
    simSign = jasmine.createSpyObj<SimSignLauncher>('SimSignLauncher', ['sign', 'signAfterSubmit', 'isEnabled']);
    simSign.sign.and.returnValue(of<SimSignOutcome>('disabled'));
    simSign.signAfterSubmit.and.returnValue(of(null));
    simSign.isEnabled.and.returnValue(of(false));

    TestBed.configureTestingModule({
      providers: [
        PreservationBookStore,
        PreservationBookFacade,
        { provide: PreservationBookService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toastService },
        { provide: SimSignLauncher, useValue: simSign },
        { provide: TranslateService, useValue: translate },
      ],
    });

    facade = TestBed.inject(PreservationBookFacade);
    store = TestBed.inject(PreservationBookStore);
  });

  describe('panel nhật ký', () => {
    it('bấm một dòng mở panel và nạp nhật ký của đúng sổ', () => {
      facade.openLogs(draft);

      expect(store.getSelectedRow()?.id).toBe(7);
      expect(service.logs).toHaveBeenCalledWith(7);
      expect(facade.logs()).toEqual([logRow]);
    });

    it('bấm lại ĐÚNG sổ đang mở thì đóng panel, không gọi lại API', () => {
      facade.openLogs(draft);
      service.logs.calls.reset();

      facade.openLogs(draft);

      expect(store.getSelectedRow()).toBeNull();
      expect(service.logs).not.toHaveBeenCalled();
    });

    it('sổ chưa có nhật ký (API lỗi) thì hiện lưới rỗng, KHÔNG bung toast lỗi', () => {
      service.logs.and.returnValue(throwError(() => new Error('down')));

      facade.openLogs(draft);

      expect(facade.logs()).toEqual([]);
      expect(toastService.error).not.toHaveBeenCalled();
    });

    it('tìm lại mà trang rỗng thì panel tự đóng và dọn nhật ký cũ', () => {
      facade.openLogs(draft);
      service.search.and.returnValue(of(page([])));

      facade.search({ keyword: 'khong-co' });

      expect(store.getSelectedRow()).toBeNull();
      expect(facade.logs()).toEqual([]);
    });

    it('đặc tả 30/09: chưa chọn dòng nào thì LUÔN mở nhật ký của bản ghi đầu trang', () => {
      const second: PreservationBook = { ...draft, id: 8, bookNo: 'STD-0002-2026' };
      service.search.and.returnValue(of(page([second, draft])));

      facade.search({});

      expect(store.getSelectedRow()?.id).toBe(8);
      expect(service.logs).toHaveBeenCalledWith(8);
    });

    it('tìm kiếm / đổi trang thì panel về lại bản ghi đầu trang', () => {
      const second: PreservationBook = { ...draft, id: 8 };
      service.search.and.returnValue(of(page([second, draft])));
      facade.search({});
      facade.openLogs(draft);
      expect(store.getSelectedRow()?.id).toBe(7);

      facade.search({ keyword: 'std' });

      expect(store.getSelectedRow()?.id).toBe(8);
    });
  });

  describe('xóa và trạng thái sổ', () => {
    it('sổ đã có chi tiết nhật ký: báo "Không thể xóa", KHÔNG mở hộp xác nhận', () => {
      facade.requestDelete({ ...draft, logCount: 2 });

      expect(toastService.warn).toHaveBeenCalledWith('qualityPreservationBook.message.deleteHasLogs');
      expect(dialog.openDialog).not.toHaveBeenCalled();
    });

    it('sổ chưa có ghi chép: mở hộp xác nhận xóa như thường', () => {
      facade.requestDelete({ ...draft, logCount: 0 });

      expect(dialog.openDialog).toHaveBeenCalled();
      expect(toastService.warn).not.toHaveBeenCalled();
    });

    it('xóa hàng loạt có sổ đã có nhật ký: báo "N sổ có chi tiết nhật ký — không thể xóa.", KHÔNG mở xác nhận', () => {
      store.setList([{ ...draft, logCount: 2 }, { ...draft, id: 8, logCount: 0 }, { ...draft, id: 9, logCount: 1 }], 3);
      store.setSelectedIds([7, 8, 9]);

      facade.confirmBulkDelete();

      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.bulkDeleteHasLogs', { count: 2 });
      expect(toastService.warn).toHaveBeenCalledWith('qualityPreservationBook.message.bulkDeleteHasLogs');
      expect(dialog.openDialog).not.toHaveBeenCalled();
      expect(service.delete).not.toHaveBeenCalled();
    });

    it('xóa hàng loạt toàn sổ chưa có ghi chép: hỏi "Xác nhận xóa" như thường', () => {
      store.setList([{ ...draft, logCount: 0 }, { ...draft, id: 8 }], 2);
      store.setSelectedIds([7, 8]);

      facade.confirmBulkDelete();

      expect(dialog.openDialog).toHaveBeenCalled();
      expect(toastService.warn).not.toHaveBeenCalled();
    });

    it('Đóng sổ phải hỏi lại; xác nhận mới gọi API rồi nạp lại bảng', () => {
      const open: PreservationBook = { ...draft, approvalStatus: 'DaDuyet', logStatus: 'da-mo' };
      service.closeBook.and.returnValue(of({ ...open, logStatus: 'da-dong' }));

      facade.confirmCloseBook(open);
      expect(service.closeBook).not.toHaveBeenCalled();
      service.search.calls.reset();
      pressConfirm();

      expect(service.closeBook).toHaveBeenCalledWith(7);
      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.closeSuccess');
      expect(service.search).toHaveBeenCalled();
    });

    it('md "Đóng sổ / Mở lại sổ": popup Đóng sổ có tiêu đề riêng, nút [Không] / [Đóng sổ], câu hỏi và thông báo kèm Số sổ', () => {
      const open: PreservationBook = { ...draft, approvalStatus: 'DaDuyet', logStatus: 'da-mo' };
      service.closeBook.and.returnValue(of({ ...open, logStatus: 'da-dong' }));

      facade.confirmCloseBook(open);

      const data = dialog.openDialog.calls.mostRecent().args[1] as Record<string, unknown>;
      expect(data['title']).toBe('qualityPreservationBook.message.closeTitle');
      expect(data['btnCancelLabel']).toBe('common.no');
      expect(data['btnConfirmLabel']).toBe('qualityPreservationBook.action.closeBook');
      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.closeConfirm', { name: '01/2026' });

      pressConfirm();
      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.closeSuccess', { name: '01/2026' });
    });

    it('md "Đóng sổ / Mở lại sổ": popup Mở lại sổ có tiêu đề riêng, nút [Không] / [Mở lại sổ], thông báo kèm Số sổ', () => {
      const closed: PreservationBook = { ...draft, approvalStatus: 'DaDuyet', logStatus: 'da-dong' };
      service.reopenBook.and.returnValue(of({ ...closed, logStatus: 'da-mo' }));

      facade.confirmReopenBook(closed);

      const data = dialog.openDialog.calls.mostRecent().args[1] as Record<string, unknown>;
      expect(data['title']).toBe('qualityPreservationBook.message.reopenTitle');
      expect(data['btnCancelLabel']).toBe('common.no');
      expect(data['btnConfirmLabel']).toBe('qualityPreservationBook.action.reopenBook');
      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.reopenConfirm', { name: '01/2026' });

      pressConfirm();
      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.reopenSuccess', { name: '01/2026' });
    });

    it('đóng sổ từ màn Xem: bản ghi đang xem được thay bằng bản backend trả về (nút đổi từ Đóng sổ sang Mở lại sổ)', () => {
      const open: PreservationBook = { ...draft, approvalStatus: 'DaDuyet', logStatus: 'da-mo' };
      const closed: PreservationBook = { ...open, logStatus: 'da-dong', reopenBlocked: false };
      service.closeBook.and.returnValue(of(closed));
      facade.openView(open);

      facade.confirmCloseBook(open);
      pressConfirm();

      expect(store.getViewMode()).toBe('view');
      expect(store.getEditingRow()?.logStatus).toBe('da-dong');
    });

    it('Mở lại sổ bị backend chặn (đã có sổ khác đang mở) thì tắt loading, không báo thành công', () => {
      const closed: PreservationBook = { ...draft, approvalStatus: 'DaDuyet', logStatus: 'da-dong' };
      service.reopenBook.and.returnValue(throwError(() => new Error('400')));

      facade.confirmReopenBook(closed);
      pressConfirm();

      expect(service.reopenBook).toHaveBeenCalledWith(7);
      expect(store.getLoading()).toBeFalse();
      expect(toastService.success).not.toHaveBeenCalled();
    });
  });

  describe('nút "Thêm chi tiết sổ" ở panel nhật ký (md dòng 63)', () => {
    /** Sổ Đã duyệt + Đã mở — điều kiện duy nhất để thêm chi tiết. */
    const openBook: PreservationBook = {
      ...draft,
      approvalStatus: 'DaDuyet',
      logStatus: 'da-mo',
      warehouseId: 40,
      goodsCategoryId: 1,
      goodsId: 11,
    };
    const newLog: PreservationLog = { checkType: 'NGAY', logDate: '2026-10-26T09:00:00', content: 'Kiểm tra', pin: '1234' };
    const checkTypes = [{ value: 'NGAY', label: 'Hàng ngày' }];

    it('mở popup Ghi chép bảo quản ở chế độ THÊM MỚI cho đúng sổ, kèm loại kiểm tra, nạp chỉ tiêu và người thực hiện', () => {
      service.criteria.and.returnValue(of([]));
      service.stockInfo.and.returnValue(of({ keeper: 'Nguyễn Văn A', keeperPosition: 'Thủ kho' }));

      facade.openAddLog(openBook, checkTypes);

      const [component, data] = dialog.openDialog.calls.mostRecent().args as [unknown, PreservationLogDialogData];
      expect(component).toBe(PreservationLogDialogComponent);
      expect(data.mode).toBe('add');
      expect(data.book).toEqual(openBook);
      expect(data.checkTypeOptions).toEqual(checkTypes);
      data.loadCriteria?.('NGAY');
      expect(service.criteria).toHaveBeenCalledWith(1, 11, 'NGAY');
      let performer: unknown;
      data.loadPerformer?.().subscribe((value) => (performer = value));
      expect(service.stockInfo).toHaveBeenCalledWith(40);
      expect(performer).toEqual({ name: 'Nguyễn Văn A', position: 'Thủ kho' });
    });

    it('lưu ghi chép trong popup thì gọi API thêm ghi chép của đúng sổ, báo thành công, rồi làm tươi nhật ký + dòng trong danh sách', () => {
      dialog.openDialog.and.returnValue(of({ record: newLog }));
      service.addLog.and.returnValue(of({ ...newLog, id: 5 }));
      facade.openLogs(openBook);
      service.logs.calls.reset();
      service.search.calls.reset();
      service.search.and.returnValue(of(page([{ ...openBook, logCount: 1 }])));

      facade.openAddLog(openBook, checkTypes);

      expect(service.addLog).toHaveBeenCalledOnceWith(7, newLog);
      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.addLogSuccess');
      // Số ghi chép đổi nên danh sách phải nạp lại (cột/nút Xóa phụ thuộc logCount); panel nạp lại nhật ký của sổ đó.
      expect(service.search).toHaveBeenCalled();
      expect(service.logs).toHaveBeenCalledWith(7);
      expect(store.getLoading()).toBeFalse();
    });

    it('đóng popup không lưu thì KHÔNG gọi API', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openAddLog(openBook, checkTypes);

      expect(service.addLog).not.toHaveBeenCalled();
      expect(toastService.success).not.toHaveBeenCalled();
    });

    it('API thêm ghi chép lỗi (vd backend chặn vì sổ vừa đóng): không báo thành công, tắt loading, không nạp lại', () => {
      dialog.openDialog.and.returnValue(of({ record: newLog }));
      service.addLog.and.returnValue(throwError(() => new Error('400')));
      service.search.calls.reset();

      facade.openAddLog(openBook, checkTypes);

      expect(toastService.success).not.toHaveBeenCalled();
      expect(store.getLoading()).toBeFalse();
      expect(service.search).not.toHaveBeenCalled();
    });

    it('sổ chưa Đã mở (Dự thảo, Chờ duyệt, Từ chối, Đã đóng) thì KHÔNG mở popup — nút vốn ẩn, đây là lớp chặn thứ hai', () => {
      for (const book of [
        draft,
        pending,
        { ...openBook, approvalStatus: 'TuChoi' as const },
        { ...openBook, logStatus: 'da-dong' as const },
      ]) {
        facade.openAddLog(book, checkTypes);
      }

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('popup "Nhập kết quả xử lý sự cố" — khối Phụ kiện CHỈ có ở sổ Vật tư - thiết bị (md 28/10)', () => {
    const incidentLog: PreservationLog = { id: 9, bookId: 7, hasIncident: true, incidentStatus: 'DANG_XU_LY' };

    const lastIncidentData = () => dialog.openDialog.calls.mostRecent().args[1] as PreservationIncidentDialogData;

    beforeEach(() => store.setSelectedRow(draft));

    it('cụm Vật tư: popup có khối Đối tượng có sự cố / Phụ kiện / Số lượng, phụ kiện nạp qua service theo sổ đang mở', () => {
      facade.setCluster('VAT_TU');

      facade.openIncident(incidentLog);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(PreservationIncidentDialogComponent);
      expect(lastIncidentData().showAccessoryBlock).toBeTrue();
      lastIncidentData().loadAccessories?.().subscribe();
      expect(service.accessoryOptions).toHaveBeenCalledOnceWith(draft);
    });

    it('cụm Lương thực / Muối (kể cả mặc định chưa chọn cụm): KHÔNG có khối Phụ kiện', () => {
      facade.openIncident(incidentLog);
      expect(lastIncidentData().showAccessoryBlock).toBeFalse();

      facade.setCluster('MUOI');
      facade.openIncident(incidentLog);
      expect(lastIncidentData().showAccessoryBlock).toBeFalse();
    });

    it('lưu kết quả xong thì nạp lại nhật ký của sổ; đóng popup không lưu thì không nạp', () => {
      dialog.openDialog.and.returnValue(of({ ...incidentLog, incidentStatus: 'DA_XU_LY' }));
      service.logs.calls.reset();

      facade.openIncident(incidentLog);
      expect(service.logs).toHaveBeenCalledOnceWith(7);

      service.logs.calls.reset();
      dialog.openDialog.and.returnValue(of(null));
      facade.openIncident(incidentLog);
      expect(service.logs).not.toHaveBeenCalled();
    });

    it('API Lưu kết quả đi đúng sổ + dòng nhật ký, kèm body của popup', () => {
      facade.setCluster('VAT_TU');
      service.saveIncident.and.returnValue(of(incidentLog));
      facade.openIncident(incidentLog);

      lastIncidentData().save({ incidentScope: 'IN_AUTHORITY', incidentSubmitForm: null, incidentHandling: 'x', documentIds: [] }).subscribe();

      expect(service.saveIncident).toHaveBeenCalledOnceWith(7, 9, jasmine.objectContaining({ incidentHandling: 'x' }));
    });
  });

  describe('luồng duyệt', () => {
    it('gửi duyệt: popup bật upload bắt buộc cho Bên ngoài (allowFile)', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openSubmitDialog(draft);

      const [component, data] = dialog.openDialog.calls.mostRecent().args;
      expect(component).toBe(SubmitApprovalDialogComponent);
      expect(data).toEqual({ allowFile: true });
    });

    it('gửi duyệt TRONG hệ thống (md 28/10): Hình thức → chọn người ký → popup "Gửi duyệt — Ký số" (PIN) → MỚI gọi submit INTERNAL', () => {
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true), of('123456'));
      service.submit.and.returnValue(of(pending));

      facade.openSubmitDialog(draft);

      expect(dialog.openDialog).toHaveBeenCalledTimes(3);
      // Lần mở thứ 2 là popup Người ký, dùng nguồn API của sổ bảo quản và đúng id sổ.
      const [signerComponent, signerData] = dialog.openDialog.calls.argsFor(1);
      expect(signerComponent).toBe(SignerPlanDialogComponent);
      expect(signerData).toEqual({ docHeaderId: 7, source: service.signerSource });
      // Lần mở thứ 3 là popup "Gửi duyệt — Ký số": người lập nhập PIN bắt buộc, nút "Ký số và gửi duyệt".
      const [pinComponent, pinData] = dialog.openDialog.calls.mostRecent().args;
      expect(pinComponent).toBe(PreservationSignDialogComponent);
      expect(pinData).toEqual({ mode: 'submit' });
      // PIN chỉ kiểm không rỗng ở FE, không gửi lên API (cùng quy ước Phê duyệt chỉ gửi khi backend cần).
      expect(service.submit).toHaveBeenCalledOnceWith(7, { signSubmitMode: 'INTERNAL' });
      expect(service.uploadApprovalDocument).not.toHaveBeenCalled();
      expect(service.search).toHaveBeenCalled();
      expect(toastService.success).toHaveBeenCalled();
    });

    it('gửi duyệt TRONG hệ thống: Hủy popup ký số → KHÔNG gửi, sổ giữ nguyên Dự thảo', () => {
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true), of(null));

      facade.openSubmitDialog(draft);

      expect(dialog.openDialog).toHaveBeenCalledTimes(3);
      expect(service.submit).not.toHaveBeenCalled();
      expect(toastService.success).not.toHaveBeenCalled();
    });

    it('gửi duyệt TRONG hệ thống: PIN toàn khoảng trắng coi như chưa nhập → không gửi', () => {
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true), of('   '));

      facade.openSubmitDialog(draft);

      expect(service.submit).not.toHaveBeenCalled();
    });

    it('gửi duyệt TRONG hệ thống khi ký SIM bật: KHÔNG hỏi PIN ở đây (PIN thu ở màn Ký số SIM sau khi gửi), gửi ngay', () => {
      simSign.isEnabled.and.returnValue(of(true));
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true));
      service.submit.and.returnValue(of(pending));

      facade.openSubmitDialog(draft);

      expect(dialog.openDialog).toHaveBeenCalledTimes(2);
      expect(service.submit).toHaveBeenCalledOnceWith(7, { signSubmitMode: 'INTERNAL' });
    });

    it('gửi duyệt TRONG hệ thống: không lấy được cấu hình ký SIM (null) → dừng, không hỏi PIN, không gửi', () => {
      simSign.isEnabled.and.returnValue(of(null));
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true));

      facade.openSubmitDialog(draft);

      expect(dialog.openDialog).toHaveBeenCalledTimes(2);
      expect(service.submit).not.toHaveBeenCalled();
    });

    it('gửi duyệt BÊN NGOÀI không ký số: KHÔNG hỏi PIN và không kiểm cấu hình SIM', () => {
      const request = { signSubmitMode: 'EXTERNAL' as const, extApprovalNo: '12/QD', extApprovalDate: '2026-10-17', file: new File(['x'], 'qd.pdf') };
      dialog.openDialog.and.returnValue(of(request));
      service.uploadApprovalDocument.and.returnValue(of(55));
      service.submit.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet' }));

      facade.openSubmitDialog(draft);

      expect(simSign.isEnabled).not.toHaveBeenCalled();
      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
    });

    it('gửi duyệt khi SIM bật (simSignRequired) ⇒ mở màn ký cho sổ đó; ký xong nạp lại sổ', () => {
      const submitted = { ...pending, simSignRequired: true };
      simSign.isEnabled.and.returnValue(of(true));
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true));
      service.submit.and.returnValue(of(submitted));
      service.getById.and.returnValue(of(pending));
      simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('signed'));

      facade.openSubmitDialog(draft);

      expect(simSign.signAfterSubmit).toHaveBeenCalledOnceWith(
        { baseUrl: SIM_SIGN_BASE.preservationBook, id: 7 },
        submitted,
      );
      expect(service.getById).toHaveBeenCalledWith(7);
    });

    it('gửi duyệt khi SIM bật mà đóng màn ký chưa ký ⇒ không nạp lại, sổ vẫn Chờ duyệt', () => {
      simSign.isEnabled.and.returnValue(of(true));
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(true));
      service.submit.and.returnValue(of({ ...pending, simSignRequired: true }));
      simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('cancelled'));

      facade.openSubmitDialog(draft);

      expect(simSign.signAfterSubmit).toHaveBeenCalledTimes(1);
      expect(service.getById).not.toHaveBeenCalled();
    });

    it('gửi duyệt TRONG hệ thống: Hủy ở popup Người ký thì KHÔNG gửi duyệt', () => {
      dialog.openDialog.and.returnValues(of({ signSubmitMode: 'INTERNAL' }), of(false));

      facade.openSubmitDialog(draft);

      expect(service.submit).not.toHaveBeenCalled();
    });

    it('gửi duyệt BÊN NGOÀI: upload file trước rồi submit kèm documentIds', () => {
      const file = new File(['x'], 'qd.pdf');
      const request = { signSubmitMode: 'EXTERNAL' as const, extApprovalNo: '12/QD', extApprovalDate: '2026-10-17', file };
      dialog.openDialog.and.returnValue(of(request));
      service.uploadApprovalDocument.and.returnValue(of(55));
      service.submit.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet' }));

      facade.openSubmitDialog(draft);

      expect(service.uploadApprovalDocument).toHaveBeenCalledOnceWith(file);
      expect(service.submit).toHaveBeenCalledOnceWith(7, request, [55]);
      // Bên ngoài không đi qua popup Người ký.
      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
    });

    it('gửi duyệt BÊN NGOÀI: upload lỗi thì không submit và tắt loading', () => {
      const request = { signSubmitMode: 'EXTERNAL' as const, file: new File(['x'], 'qd.pdf') };
      dialog.openDialog.and.returnValue(of(request));
      service.uploadApprovalDocument.and.returnValue(throwError(() => new Error('413')));

      facade.openSubmitDialog(draft);

      expect(service.submit).not.toHaveBeenCalled();
      expect(store.getLoading()).toBeFalse();
    });

    it('gửi duyệt: bấm Hủy trong popup thì KHÔNG gọi API nào', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openSubmitDialog(draft);

      expect(service.submit).not.toHaveBeenCalled();
      expect(service.uploadApprovalDocument).not.toHaveBeenCalled();
    });

    it('từ chối: lý do rỗng (người dùng đóng popup) thì không gọi reject', () => {
      dialog.openDialog.and.returnValue(of(''));

      facade.openRejectDialog(pending);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(RejectDialogComponent);
      expect(service.reject).not.toHaveBeenCalled();
    });

    it('từ chối: popup mang tiêu đề riêng của sổ "Từ chối phê duyệt sổ", không dùng "Từ chối chứng từ" mặc định (tester 16/10)', () => {
      facade.openRejectDialog(pending);

      const labels = dialog.openDialog.calls.mostRecent().args[1] as { titleKey?: string };
      expect(labels.titleKey).toBe('qualityPreservationBook.reject.title');
    });

    it('từ chối: có lý do thì gửi kèm lý do', () => {
      dialog.openDialog.and.returnValue(of('Thiếu chữ ký thủ kho'));
      service.reject.and.returnValue(of({ ...pending, approvalStatus: 'TuChoi' }));

      facade.openRejectDialog(pending);

      expect(service.reject).toHaveBeenCalledWith(7, 'Thiếu chữ ký thủ kho');
    });

    it('phê duyệt (tester 16/10): mở popup "Phê duyệt — Ký số" (Loại chữ ký số, Chứng thư số, PIN) và gửi PIN lên API', () => {
      dialog.openDialog.and.returnValue(of('1234'));
      service.approve.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet' }));

      facade.openApproveDialog(pending);

      const [component, data] = dialog.openDialog.calls.mostRecent().args;
      expect(component).toBe(PreservationSignDialogComponent);
      expect(data).toEqual({ mode: 'book', bookNo: pending.bookNo });
      expect(service.approve).toHaveBeenCalledOnceWith(7, '1234');
    });

    describe('ký số SIM', () => {
      it('SIM bật: mở màn ký SIM thay popup PIN, ký xong thì nạp lại sổ, KHÔNG gọi API duyệt cũ', () => {
        simSign.sign.and.returnValue(of<SimSignOutcome>('signed'));
        const signed: PreservationBook = { ...pending, approvalStatus: 'DaDuyet' };
        service.getById.and.returnValue(of(signed));

        facade.openApproveDialog(pending);

        expect(simSign.sign).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.preservationBook, id: 7 });
        expect(dialog.openDialog).not.toHaveBeenCalledWith(PreservationSignDialogComponent, jasmine.anything(), jasmine.anything());
        expect(service.approve).not.toHaveBeenCalled();
        expect(service.getById).toHaveBeenCalledWith(7);
        expect(service.search).toHaveBeenCalled();
      });

      it('SIM bật, người dùng bỏ ký: không làm gì', () => {
        simSign.sign.and.returnValue(of<SimSignOutcome>('cancelled'));
        service.search.calls.reset();

        facade.openApproveDialog(pending);

        expect(service.approve).not.toHaveBeenCalled();
        expect(service.getById).not.toHaveBeenCalled();
        expect(service.search).not.toHaveBeenCalled();
      });
    });

    it('phê duyệt: đóng popup PIN (không nhập) thì KHÔNG gọi API', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openApproveDialog(pending);

      expect(service.approve).not.toHaveBeenCalled();
    });

    it('phê duyệt: backend trả warning thì hiện toast cảnh báo', () => {
      service.approve.and.returnValue(of({ ...pending, warning: 'Chưa đủ chữ ký' }));

      facade.approve(7, '1234');

      expect(toastService.warn).toHaveBeenCalledWith('Chưa đủ chữ ký');
    });

    it('phê duyệt: không có warning thì không bung toast cảnh báo', () => {
      service.approve.and.returnValue(of(pending));

      facade.approve(7, '1234');

      expect(toastService.warn).not.toHaveBeenCalled();
    });

    it('phê duyệt chưa đủ 4 chân ký: báo "Đã ghi nhận ký số của <chân ký>." (TC_QLCL_STDBQ_0304)', () => {
      service.approve.and.returnValue(of({ ...pending, signedStepName: 'Thủ kho' }));

      facade.approve(7, '1234');

      expect(translate.instant).toHaveBeenCalledWith('qualityPreservationBook.message.approveStep', { step: 'Thủ kho' });
      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.approveStep');
    });

    it('phê duyệt đủ 4 chân ký: báo "Đã ghi nhận ký số — … chuyển trạng thái Đã duyệt."', () => {
      service.approve.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet', signedStepName: 'Chi cục trưởng' }));

      facade.approve(7, '1234');

      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.approveDone');
    });

    it('gửi duyệt trong hệ thống / bên ngoài: câu báo theo đặc tả (TC_QLCL_STDBQ_0238)', () => {
      service.submit.and.returnValue(of(pending));

      facade.submitForApproval(7, { signSubmitMode: 'INTERNAL' } as never);
      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.submitSuccess');

      facade.submitForApproval(7, { signSubmitMode: 'EXTERNAL' } as never);
      expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.submitExternalSuccess');
    });

    it('đang ở trang chi tiết: duyệt xong cập nhật bản ghi đang mở VÀ nạp lại bảng', () => {
      const approved: PreservationBook = { ...pending, approvalStatus: 'DaDuyet' };
      service.approve.and.returnValue(of(approved));
      facade.openView(pending);
      service.search.calls.reset();

      facade.approve(7, '1234');

      // Không nạp lại thì bấm Quay lại vẫn thấy trạng thái cũ cho tới khi F5.
      expect(store.getEditingRow()?.approvalStatus).toBe('DaDuyet');
      expect(store.getViewMode()).toBe('view');
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('API duyệt lỗi thì tắt loading để màn không treo', () => {
      service.approve.and.returnValue(throwError(() => new Error('500')));

      facade.approve(7, '1234');

      expect(store.getLoading()).toBeFalse();
    });
  });

  describe('xem và tải văn bản PDF', () => {
    const open = (row: PreservationBook) => {
      facade.openDocumentPreview(row);
      return dialog.openDialog.calls.mostRecent().args as [unknown, DocumentPrintPreviewData];
    };

    it('popup "Xem trước" + dòng "Vai trò đăng nhập" + khung "XEM TRƯỚC MẪU SỔ THEO DÕI BẢO QUẢN" (TC_QLCL_STDBQ_0090)', () => {
      service.render.and.returnValue(of(new Blob()));

      const [, data] = open(draft);

      expect(data.title).toBe('qualityPreservationBook.print.previewTitle');
      expect(data.subtitle).toBe('qualityPreservationBook.print.loginRole');
      expect(data.banner).toBe('qualityPreservationBook.print.previewFrame');
    });

    it('mở popup PDF với nguồn /render của đúng sổ', () => {
      service.render.and.returnValue(of(new Blob()));

      const [component, data] = open(draft);
      data.source$.subscribe();

      expect(component).toBe(DocumentPrintPreviewDialogComponent);
      expect(service.render).toHaveBeenCalledWith(7);
    });

    it('Phê duyệt/Từ chối chỉ hiện khi Chờ duyệt VÀ canSign = true', () => {
      expect(open({ ...pending, canSign: true })[1].canDecide).toBeTrue();
      expect(open({ ...pending, canSign: false })[1].canDecide).toBeFalse();
      expect(open(pending)[1].canDecide).toBeFalse();
      expect(open({ ...draft, canSign: true })[1].canDecide).toBeFalse();
    });

    it('bấm Phê duyệt trong popup PDF thì mở popup Phê duyệt — Ký số', () => {
      dialog.openDialog.and.returnValues(of('approve'), of('9999'));
      service.approve.and.returnValue(of(pending));

      facade.openDocumentPreview({ ...pending, canSign: true });

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(PreservationSignDialogComponent);
      expect(service.approve).toHaveBeenCalledWith(7, '9999');
    });

    it('bấm Từ chối trong popup PDF thì mở popup lý do', () => {
      dialog.openDialog.and.returnValues(of('reject'), of('Sai số liệu'));
      service.reject.and.returnValue(of(pending));

      facade.openDocumentPreview({ ...pending, canSign: true });

      expect(service.reject).toHaveBeenCalledWith(7, 'Sai số liệu');
    });

    /** Chạy Tải xuống với header cho trước, trả tên file mà trình duyệt được yêu cầu lưu. */
    const downloadWith = (headers: Record<string, string>): string[] => {
      const names: string[] = [];
      spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
        names.push(this.download);
      });
      service.download.and.returnValue(of(new HttpResponse<Blob>({ body: new Blob(['x']), status: 200, headers: new HttpHeaders(headers) })));
      facade.downloadDocument(draft);
      return names;
    };

    it('Tải xuống: gọi render attachment, lấy tên file từ Content-Disposition, tắt loading', () => {
      const names = downloadWith({ 'Content-Disposition': "attachment; filename*=UTF-8''so-bq-01.pdf" });

      expect(service.download).toHaveBeenCalledWith(7);
      expect(names).toEqual(['so-bq-01.pdf']);
      expect(store.getLoading()).toBeFalse();
    });

    it('Tải xuống: thiếu Content-Disposition thì đặt tên theo số sổ', () => {
      expect(downloadWith({})).toEqual(['so-theo-doi-bao-quan-01/2026.pdf']);
    });

    it('Tải xuống lỗi thì tắt loading', () => {
      service.download.and.returnValue(throwError(() => new Error('500')));

      facade.downloadDocument(draft);

      expect(store.getLoading()).toBeFalse();
    });
  });

  describe('xuất danh sách', () => {
    it('xuất theo ĐÚNG điều kiện lọc đang áp dụng', () => {
      service.exportList.and.returnValue(of(new Blob(['x'])));
      facade.search({ keyword: 'gao', siteId: 20 });

      facade.exportList();

      expect(service.exportList).toHaveBeenCalledWith(
        jasmine.objectContaining({ keyword: 'gao', siteId: 20 }),
      );
      expect(store.getLoading()).toBeFalse();
    });

    it('xuất lỗi thì tắt loading', () => {
      service.exportList.and.returnValue(throwError(() => new Error('500')));

      facade.exportList();

      expect(store.getLoading()).toBeFalse();
    });
  });

  it('Lưu xong: báo "Đã lưu sổ theo dõi bảo quản" và chuyển sang màn Xem chi tiết (md dòng 131; TC_QLCL_STDBQ_0142)', () => {
    const saved: PreservationBook = { ...draft, id: 9, bookNo: 'STD-0001-2026' };
    facade.openCreate();

    facade.handleFormSaved({ record: saved, savedMode: 'add' });

    expect(store.getViewMode()).toBe('view');
    expect(facade.editingRow()?.id).toBe(9);
    expect(toastService.success).toHaveBeenCalledWith('qualityPreservationBook.message.saveSuccess');
  });

  it('Xem văn bản ở Thêm mới: mở popup Xem trước theo dữ liệu form chưa lưu, không có Phê duyệt / Từ chối', () => {
    const payload = { id: undefined, bookNo: null, warehouseId: 40, qty: null } as PreservationBookRequest;
    service.preview.and.returnValue(of(new Blob(['pdf'])));
    dialog.openDialog.and.returnValue(of(undefined));

    facade.openDraftPreview(payload);

    expect(service.preview).toHaveBeenCalledOnceWith(payload);
    const data = dialog.openDialog.calls.mostRecent().args[1] as { canDecide: boolean };
    expect(data.canDecide).toBeFalse();
  });

  it('tên bản ghi trong hộp xác nhận xóa dùng Số sổ', () => {
    service.delete.and.returnValue(of(undefined));

    facade.confirmDelete(draft);
    const data = dialog.openDialog.calls.mostRecent().args[1] as { description: string };

    expect(data.description).toContain('qualityPreservationBook.message.deleteConfirm');
  });
});
