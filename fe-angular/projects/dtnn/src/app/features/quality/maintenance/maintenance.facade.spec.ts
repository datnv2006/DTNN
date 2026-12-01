import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import { PreservationSignDialogComponent } from '../preservation-book/components/preservation-sign-dialog/preservation-sign-dialog.component';
import { RejectDialogComponent } from '../shared/components/reject-dialog/reject-dialog.component';
import { SubmitApprovalDialogComponent } from '../shared/components/submit-approval-dialog/submit-approval-dialog.component';
import { WarrantyLogDialogComponent } from './components/warranty-log-dialog/warranty-log-dialog.component';
import { MAINTENANCE_APPROVAL_STATUS_OPTIONS, maintenanceTab } from './constants/maintenance.const';
import type { MaintenanceRecord, WarrantySubmitChoice } from './dto/maintenance.dto';
import { MaintenanceFacade } from './maintenance.facade';
import { MaintenanceService } from './services/maintenance.service';
import { MaintenanceStore } from './store/maintenance.store';

describe('MaintenanceFacade', () => {
  let facade: MaintenanceFacade;
  let store: MaintenanceStore;
  let service: jasmine.SpyObj<MaintenanceService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toastService: jasmine.SpyObj<ToastService>;

  const row: MaintenanceRecord = { id: 7, docNo: 'BH-2026-0001', serviceType: 'WARRANTY', approvalStatus: 'DuThao' };
  const pending: MaintenanceRecord = { ...row, approvalStatus: 'ChoDuyet' };
  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageSize: 10 };

  /** Ref giả cho hộp xác nhận — chỉ cần `close`. */
  const fakeRef = () => jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

  /** Lấy `submitHandler` của lần mở DialogConfirm gần nhất rồi bấm xác nhận. */
  const pressConfirm = () => {
    const data = dialog.openDialog.calls.mostRecent().args[1] as { submitHandler: (ref: DynamicDialogRef) => void };
    const ref = fakeRef();
    data.submitHandler(ref);
    return ref;
  };

  beforeEach(() => {
    service = jasmine.createSpyObj<MaintenanceService>('MaintenanceService', [
      'search',
      'delete',
      'serviceLogs',
      'warrantyLogs',
      'submit',
      'uploadApprovalDocument',
      'approve',
      'reject',
      'exportList',
      'exportMaintenanceList',
    ]);
    service.search.and.returnValue(of(emptyPage));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        MaintenanceStore,
        MaintenanceFacade,
        { provide: MaintenanceService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toastService },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(MaintenanceFacade);
    store = TestBed.inject(MaintenanceStore);
  });

  describe('danh sách', () => {
    it('init() mở tab Bảo hành, tìm trang 1 với serviceType của tab, sắp theo Ngày bắt đầu BH giảm dần', () => {
      facade.init();

      expect(store.getActiveTab()).toBe('bao-hanh');
      const params = service.search.calls.mostRecent().args[0];
      expect(params.page).toBe(1);
      expect(params.serviceType).toBe(maintenanceTab('bao-hanh').serviceType);
      expect(params.sortField).toBe('warrantyStartDate');
      expect(params.sortDirection).toBe('DESC');
    });

    it('tab Bảo dưỡng giữ sắp xếp mặc định (không ép Ngày bắt đầu BH)', () => {
      facade.init();
      facade.changeTab('bao-duong');

      expect(service.search.calls.mostRecent().args[0].sortField).not.toBe('warrantyStartDate');
    });

    it('tab Bảo hành: tải xong tự chọn dòng đầu trang cho panel THÔNG TIN BẢO HÀNH và nạp lịch sử', () => {
      const second: MaintenanceRecord = { ...row, id: 8 };
      service.search.and.returnValue(of({ ...emptyPage, content: [row, second], totalElements: 2 }));
      service.serviceLogs.and.returnValue(of([second]));

      facade.init();

      expect(store.getSelectedRow()?.id).toBe(7);
      expect(service.serviceLogs).toHaveBeenCalledWith(7);
    });

    it('tab Bảo hành: tải lại mà dòng đang chọn còn trong trang thì GIỮ dòng đó (bản mới vừa tải)', () => {
      const second: MaintenanceRecord = { ...row, id: 8, docNo: 'BH-2026-0002' };
      service.search.and.returnValue(of({ ...emptyPage, content: [row, second], totalElements: 2 }));
      service.serviceLogs.and.returnValue(of([]));
      facade.init();
      facade.selectWarrantyRow(second);

      const refreshed: MaintenanceRecord = { ...second, approvalStatus: 'ChoDuyet' };
      service.search.and.returnValue(of({ ...emptyPage, content: [row, refreshed], totalElements: 2 }));
      facade.changePage({ page: 0, rows: 10, first: 0 } as never);

      expect(store.getSelectedRow()).toEqual(refreshed);
    });

    it('tab Bảo hành: trang rỗng thì đóng panel', () => {
      store.setSelectedRow(row);

      facade.init();

      expect(store.getSelectedRow()).toBeNull();
    });

    it('selectWarrantyRow() bấm lại đúng dòng vẫn giữ panel (khác Bảo dưỡng: bấm lại là đóng)', () => {
      service.serviceLogs.and.returnValue(of([]));

      facade.selectWarrantyRow(row);
      facade.selectWarrantyRow(row);

      expect(store.getSelectedRow()).toEqual(row);
    });

    it('downloadRow() tải CSV 1 dòng tên Bao-hanh-vat-tu-thiet-bi-<id>.csv', () => {
      const save = spyOn(facade as unknown as { saveBlob: (b: Blob, n: string) => void }, 'saveBlob');

      facade.downloadRow({ ...row, goodsName: 'Phao', manufactureYear: 2025, origin: 'Việt Nam' });

      expect(save).toHaveBeenCalledWith(jasmine.any(Blob), 'Bao-hanh-vat-tu-thiet-bi-7.csv');
    });

    it('downloadRow() tab Bảo hành: đúng 4 cột Loại vật tư thiết bị, Tên hàng, Trạng thái bảo hành, Trạng thái (md 28/10)', async () => {
      const save = spyOn(facade as unknown as { saveBlob: (b: Blob, n: string) => void }, 'saveBlob');

      facade.downloadRow({
        ...row,
        goodsCategoryName: 'Vật tư cứu sinh',
        goodsName: 'Phao áo cứu sinh',
        manufactureYear: 2025,
        origin: 'xuất xứ trong nước',
        warrantyState: 'ACTIVE',
        serialNo: 'KHONG-XUAT-HIEN',
      });

      const blob = save.calls.mostRecent().args[0] as Blob;
      const lines = (await blob.text()).replace('\uFEFF', '').trim().split(/\r?\n/);
      expect(lines[0]).toBe('"Loại vật tư thiết bị","Tên hàng","Trạng thái bảo hành","Trạng thái"');
      expect(lines[1]).toBe(
        '"Vật tư cứu sinh","Phao áo cứu sinh - 2025 - xuất xứ trong nước","Còn bảo hành","Dự thảo"',
      );
      expect(lines.length).toBe(2);
    });

    it('changeTab() về trang đầu, bỏ chọn và tìm theo serviceType của tab mới', () => {
      facade.init();
      store.setCurrentPage(3);
      store.setSelectedIds([1, 2]);

      facade.changeTab('bao-duong');

      expect(store.getCurrentPage()).toBe(0);
      expect(store.getSelectedIds()).toEqual([]);
      expect(service.search.calls.mostRecent().args[0].serviceType).toBe(maintenanceTab('bao-duong').serviceType);
    });

    it('openServiceLogs() bấm lại đúng dòng đang mở thì đóng panel', () => {
      service.serviceLogs.and.returnValue(of([row]));

      facade.openServiceLogs(row);
      expect(store.getSelectedRow()).toEqual(row);
      expect(facade.serviceLogs()).toEqual([row]);

      facade.openServiceLogs(row);
      expect(store.getSelectedRow()).toBeNull();
    });

    it('openServiceLogs() lỗi thì hiện lưới rỗng, không toast', () => {
      service.serviceLogs.and.returnValue(throwError(() => new Error('404')));

      facade.openServiceLogs(row);

      expect(facade.serviceLogs()).toEqual([]);
      expect(facade.serviceLogsLoading()).toBeFalse();
      expect(toastService.error).not.toHaveBeenCalled();
    });
  });

  describe('tab Bảo hành — Lưu / Lưu và gửi duyệt / Gửi duyệt (bao-hanh-vt-tb.md 28/10)', () => {
    const approved: MaintenanceRecord = { ...row, approvalStatus: 'DaDuyet' };
    const internal: WarrantySubmitChoice = { request: { signSubmitMode: 'INTERNAL' } };
    const externalFile = new File(['x'], 'vanban.pdf', { type: 'application/pdf' });
    const external: WarrantySubmitChoice = {
      request: { signSubmitMode: 'EXTERNAL', extApprovalNo: 'VB-01/2026', extApprovalDate: '2026-10-20' },
      file: externalFile,
    };
    /** Kết quả popup "Hình thức gửi duyệt" như `SubmitApprovalDialogComponent` trả về (kèm `file`). */
    const internalPopup = { signSubmitMode: 'INTERNAL', extApprovalNo: null, extApprovalDate: null, file: null };
    const externalPopup = { ...external.request, file: externalFile };

    beforeEach(() => store.setActiveTab('bao-hanh'));

    it('Lưu: báo "Đã lưu hồ sơ bảo hành (Dự thảo).", ở lại màn chi tiết chế độ Xem, không popup', () => {
      facade.handleFormSaved({ savedMode: 'create', record: row } as never);

      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.warrantySaved');
      expect(facade.viewMode()).toBe('view');
      expect(facade.editingRow()).toEqual(row);
      expect(dialog.openDialog).not.toHaveBeenCalled();
      expect(service.submit).not.toHaveBeenCalled();
    });

    it('Lưu và gửi duyệt (trong hệ thống): popup + PIN đã hỏi TRƯỚC khi lưu — ở đây chỉ gửi duyệt, sang Chờ duyệt, báo "Đã lưu và gửi duyệt…"', () => {
      service.submit.and.returnValue(of(pending));

      facade.handleFormSaved({ savedMode: 'create', record: row, submitAfterSave: true, submitChoice: internal } as never);

      expect(dialog.openDialog).not.toHaveBeenCalled();
      expect(service.uploadApprovalDocument).not.toHaveBeenCalled();
      expect(service.submit).toHaveBeenCalledOnceWith(row.id, internal.request);
      expect(toastService.success).toHaveBeenCalledOnceWith('qualityMaintenance.message.warrantySavedAndSubmitted');
      expect(facade.viewMode()).toBe('view');
      expect(facade.editingRow()).toEqual(pending);
    });

    it('Lưu và gửi duyệt (bên ngoài): tải văn bản lên TRƯỚC rồi gửi duyệt → Đã duyệt, báo câu "phê duyệt bên ngoài"', () => {
      const order: string[] = [];
      service.uploadApprovalDocument.and.callFake(() => {
        order.push('upload');
        return of(null);
      });
      service.submit.and.callFake(() => {
        order.push('submit');
        return of(approved);
      });

      facade.handleFormSaved({ savedMode: 'create', record: row, submitAfterSave: true, submitChoice: external } as never);

      expect(service.uploadApprovalDocument).toHaveBeenCalledOnceWith(row.id, externalFile);
      expect(service.submit).toHaveBeenCalledOnceWith(row.id, external.request);
      expect(order).toEqual(['upload', 'submit']);
      expect(toastService.success).toHaveBeenCalledOnceWith('qualityMaintenance.message.warrantySavedAndSubmittedExternal');
      expect(facade.editingRow()).toEqual(approved);
    });

    it('Lưu và gửi duyệt mà gửi duyệt lỗi: hồ sơ đã lưu vẫn mở ở màn Xem (Dự thảo), không báo thành công', () => {
      service.submit.and.returnValue(throwError(() => new Error('400')));

      facade.handleFormSaved({ savedMode: 'create', record: row, submitAfterSave: true, submitChoice: internal } as never);

      expect(facade.viewMode()).toBe('view');
      expect(facade.editingRow()).toEqual(row);
      expect(toastService.success).not.toHaveBeenCalled();
      expect(store.getLoading()).toBeFalse();
    });

    it('Lưu và gửi duyệt mà không kèm lựa chọn gửi duyệt (không xảy ra từ form): chỉ coi là Lưu, không tự gửi', () => {
      facade.handleFormSaved({ savedMode: 'create', record: row, submitAfterSave: true } as never);

      expect(service.submit).not.toHaveBeenCalled();
      expect(toastService.success).toHaveBeenCalledOnceWith('qualityMaintenance.message.warrantySaved');
    });

    it('Gửi duyệt ở màn Xem (trong hệ thống): popup Hình thức gửi duyệt → popup "Gửi duyệt — Ký số" (PIN) → Chờ duyệt', () => {
      dialog.openDialog.and.returnValues(of(internalPopup), of('123456'));
      service.submit.and.returnValue(of(pending));
      store.setViewMode('view', row);

      facade.openSubmitDialog(row);

      expect(dialog.openDialog).toHaveBeenCalledTimes(2);
      expect(dialog.openDialog.calls.argsFor(0)[0]).toBe(SubmitApprovalDialogComponent);
      expect(dialog.openDialog.calls.argsFor(1)[0]).toBe(PreservationSignDialogComponent);
      expect(dialog.openDialog.calls.argsFor(1)[1]).toEqual({ mode: 'submit' });
      expect(service.submit).toHaveBeenCalledOnceWith(row.id, { signSubmitMode: 'INTERNAL' });
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.warrantySubmitted');
      expect(facade.editingRow()).toEqual(pending);
    });

    it('popup Hình thức gửi duyệt của hồ sơ bảo hành: cho tải tệp, Số văn bản tối đa 100 ký tự, tệp .pdf .doc .docx .png .jpg .jpeg', () => {
      facade.askWarrantySubmitChoice().subscribe();

      const options = dialog.openDialog.calls.argsFor(0)[1] as Record<string, unknown>;
      expect(options['allowFile']).toBeTrue();
      expect(options['extApprovalNoMaxLength']).toBe(100);
      expect(options['fileAccept']).toBe('.pdf,.doc,.docx,.png,.jpg,.jpeg');
    });

    it('Gửi duyệt: bấm Hủy ở popup Hình thức gửi duyệt → không hỏi PIN, không gọi API, hồ sơ giữ Dự thảo', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openSubmitDialog(row);

      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
      expect(service.submit).not.toHaveBeenCalled();
    });

    it('Gửi duyệt: Hủy popup ký số → không gửi, hồ sơ giữ Dự thảo', () => {
      dialog.openDialog.and.returnValues(of(internalPopup), of(null));

      facade.openSubmitDialog(row);

      expect(dialog.openDialog).toHaveBeenCalledTimes(2);
      expect(service.submit).not.toHaveBeenCalled();
      expect(toastService.success).not.toHaveBeenCalled();
    });

    it('Gửi duyệt bên ngoài: KHÔNG ký số (không popup PIN), tải văn bản rồi sang thẳng Đã duyệt, báo câu "phê duyệt bên ngoài"', () => {
      dialog.openDialog.and.returnValue(of(externalPopup));
      service.uploadApprovalDocument.and.returnValue(of(null));
      service.submit.and.returnValue(of(approved));
      store.setViewMode('view', row);

      facade.openSubmitDialog(row);

      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
      expect(service.uploadApprovalDocument).toHaveBeenCalledOnceWith(row.id, externalFile);
      // `file` không đi lên API submit — văn bản đã được tải lên riêng.
      expect(service.submit).toHaveBeenCalledOnceWith(row.id, external.request);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.warrantySubmittedExternal');
      expect(facade.editingRow()).toEqual(approved);
    });

    it('Gửi duyệt bên ngoài mà tải văn bản lỗi → KHÔNG gọi submit (hồ sơ chưa đổi trạng thái), tắt loading', () => {
      dialog.openDialog.and.returnValue(of(externalPopup));
      service.uploadApprovalDocument.and.returnValue(throwError(() => new Error('upload')));

      facade.openSubmitDialog(row);

      expect(service.submit).not.toHaveBeenCalled();
      expect(toastService.success).not.toHaveBeenCalled();
      expect(store.getLoading()).toBeFalse();
    });
  });

  describe('tab Bảo hành — Phê duyệt có PIN / Từ chối (bao-hanh-vt-tb.md 28/10)', () => {
    let translate: jasmine.Spy;

    beforeEach(() => {
      store.setActiveTab('bao-hanh');
      translate = spyOn(TestBed.inject(TranslateService), 'instant').and.callFake((key: string) => key);
    });

    it('Phê duyệt: popup "Phê duyệt — Ký số" (dòng hướng dẫn riêng, không có dòng Chứng từ); nhập PIN mới chuyển Đã duyệt', () => {
      const approved: MaintenanceRecord = { ...pending, approvalStatus: 'DaDuyet' };
      dialog.openDialog.and.returnValue(of('123456'));
      service.approve.and.returnValue(of(approved));
      store.setViewMode('view', pending);

      facade.confirmApprove(pending);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(PreservationSignDialogComponent);
      expect(dialog.openDialog.calls.mostRecent().args[1]).toEqual({
        mode: 'approve',
        hintKey: 'qualityMaintenance.sign.approveHint',
      });
      expect(service.approve).toHaveBeenCalledOnceWith(pending.id);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.warrantyApproved');
      expect(facade.editingRow()).toEqual(approved);
    });

    it('Phê duyệt: Hủy popup ký số → giữ Chờ duyệt, không gọi API', () => {
      dialog.openDialog.and.returnValue(of(null));
      store.setViewMode('view', pending);

      facade.confirmApprove(pending);

      expect(service.approve).not.toHaveBeenCalled();
      expect(toastService.success).not.toHaveBeenCalled();
      expect(facade.editingRow()).toEqual(pending);
    });

    it('Từ chối: popup "Từ chối phê duyệt" — nút "Xác nhận từ chối", nút "Đóng", câu báo "Vui lòng nhập lý do từ chối."', () => {
      dialog.openDialog.and.returnValue(of(null));

      facade.openRejectDialog(pending);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(RejectDialogComponent);
      expect(dialog.openDialog.calls.mostRecent().args[1]).toEqual({
        titleKey: 'qualityMaintenance.reject.title',
        confirmKey: 'qualityWorkflow.reject.confirm',
        closeKey: 'common.close',
        requiredMessageKey: 'qualityMaintenance.reject.required',
      });
      expect(service.reject).not.toHaveBeenCalled();
    });

    it('Từ chối: báo "Đã từ chối hồ sơ bảo hành. Lý do: <lý do>" — truyền lý do vào câu thông báo', () => {
      dialog.openDialog.and.returnValue(of('Sai số serial'));
      service.reject.and.returnValue(of({ ...pending, approvalStatus: 'TuChoi' }));

      facade.openRejectDialog(pending);

      expect(translate).toHaveBeenCalledWith('qualityMaintenance.message.warrantyRejected', { reason: 'Sai số serial' });
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.warrantyRejected');
    });
  });

  describe('lưu và xóa ở trang chi tiết (tab Bảo dưỡng — luồng cũ)', () => {
    beforeEach(() => store.setActiveTab('bao-duong'));

    it('Lưu (thêm mới) ở lại màn, chuyển sang chế độ Xem, không mở gửi duyệt', () => {
      facade.handleFormSaved({ savedMode: 'create', record: row } as never);

      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.createSuccess');
      expect(facade.viewMode()).toBe('view');
      expect(facade.editingRow()).toEqual(row);
      expect(dialog.openDialog).not.toHaveBeenCalled();
    });

    it('Lưu (sửa) hiện toast updateSuccess', () => {
      facade.handleFormSaved({ savedMode: 'edit', record: row } as never);

      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.updateSuccess');
    });

    it('Lưu và gửi duyệt mở popup Hình thức gửi duyệt ngay sau khi lưu', () => {
      facade.handleFormSaved({ savedMode: 'create', record: row, submitAfterSave: true } as never);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(SubmitApprovalDialogComponent);
    });

    it('lưu nhưng không có bản ghi trả về thì quay lại danh sách', () => {
      store.setViewMode('create', null);

      facade.handleFormSaved({ savedMode: 'create' } as never);

      expect(facade.viewMode()).toBe('list');
    });

    it('handleFormDelete() xác nhận xong thì xóa và quay lại danh sách', () => {
      service.delete.and.returnValue(of(void 0));
      store.setViewMode('view', row);

      facade.handleFormDelete();
      expect(service.delete).not.toHaveBeenCalled();
      const ref = pressConfirm();

      expect(service.delete).toHaveBeenCalledWith(row.id);
      expect(ref.close).toHaveBeenCalledWith(true);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.deleteSuccess');
      expect(facade.viewMode()).toBe('list');
    });

    it('handleFormDelete() khi chưa mở bản ghi nào thì không làm gì', () => {
      facade.handleFormDelete();

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('luồng duyệt', () => {
    beforeEach(() => store.setActiveTab('bao-duong'));

    it('Gửi duyệt (tab Bảo dưỡng): chọn hình thức rồi gọi submit, toolbar đổi theo bản ghi mới', () => {
      const request = { signSubmitMode: 'INTERNAL' as const };
      dialog.openDialog.and.returnValue(of(request));
      service.submit.and.returnValue(of(pending));
      store.setViewMode('view', row);

      facade.openSubmitDialog(row);

      expect(service.submit).toHaveBeenCalledWith(row.id, request);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.submitSuccess');
      expect(facade.editingRow()).toEqual(pending);
      expect(store.getLoading()).toBeFalse();
    });

    it('Gửi duyệt: bấm Hủy ở popup thì không gọi API', () => {
      facade.openSubmitDialog(row);

      expect(service.submit).not.toHaveBeenCalled();
    });

    it('Gửi duyệt lỗi thì tắt loading, không toast thành công (interceptor đã báo lỗi)', () => {
      dialog.openDialog.and.returnValue(of({ signSubmitMode: 'INTERNAL' }));
      service.submit.and.returnValue(throwError(() => new Error('400')));

      facade.openSubmitDialog(row);

      expect(store.getLoading()).toBeFalse();
      expect(toastService.success).not.toHaveBeenCalled();
      expect(toastService.error).not.toHaveBeenCalled();
    });

    it('Phê duyệt: chỉ gọi approve sau khi xác nhận', () => {
      service.approve.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet' }));

      facade.confirmApprove(pending);
      expect(service.approve).not.toHaveBeenCalled();
      pressConfirm();

      expect(service.approve).toHaveBeenCalledWith(pending.id);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.approveSuccess');
    });

    it('Phê duyệt ở màn danh sách thì không nhảy sang trang chi tiết', () => {
      service.approve.and.returnValue(of({ ...pending, approvalStatus: 'DaDuyet' }));

      facade.confirmApprove(pending);
      pressConfirm();

      expect(facade.viewMode()).toBe('list');
    });

    it('Từ chối: nhập lý do thì gọi reject kèm lý do', () => {
      dialog.openDialog.and.returnValue(of('Sai số serial'));
      service.reject.and.returnValue(of({ ...pending, approvalStatus: 'TuChoi' }));

      facade.openRejectDialog(pending);

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(RejectDialogComponent);
      expect(service.reject).toHaveBeenCalledWith(pending.id, 'Sai số serial');
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.maintenanceRejected');
    });

    it('Từ chối: đóng popup không nhập lý do thì không gọi API', () => {
      facade.openRejectDialog(pending);

      expect(service.reject).not.toHaveBeenCalled();
    });

    it('KHÔNG có Hủy văn bản (bao-hanh-vt-tb.md 01/10): facade không còn hàm hủy, trạng thái lọc không có Đã hủy', () => {
      expect((facade as unknown as Record<string, unknown>)['openCancelDialog']).toBeUndefined();
      expect(MAINTENANCE_APPROVAL_STATUS_OPTIONS.map((option) => option.value)).toEqual([
        'DuThao',
        'ChoDuyet',
        'DaDuyet',
        'TuChoi',
      ]);
    });
  });

  describe('Nhật ký bảo hành', () => {
    it('chưa chọn Loại vật tư thiết bị thì mở popup báo chưa chọn, không gọi API', () => {
      facade.openWarrantyLogs(null);

      expect(service.warrantyLogs).not.toHaveBeenCalled();
      const [component, data] = dialog.openDialog.calls.mostRecent().args;
      expect(component).toBe(WarrantyLogDialogComponent);
      expect(data).toEqual({ rows: [], noCategory: true });
    });

    it('đã chọn loại thì lấy nhật ký cùng loại, bỏ chính hồ sơ đang mở', () => {
      service.warrantyLogs.and.returnValue(of([row]));

      facade.openWarrantyLogs(5, 7);

      expect(service.warrantyLogs).toHaveBeenCalledWith(5, 7);
      expect(dialog.openDialog.calls.mostRecent().args[1]).toEqual({ rows: [row], noCategory: false });
    });

    it('lấy nhật ký lỗi thì vẫn mở popup với bảng rỗng', () => {
      service.warrantyLogs.and.returnValue(throwError(() => new Error('500')));

      facade.openWarrantyLogs(5);

      expect(dialog.openDialog.calls.mostRecent().args[1]).toEqual({ rows: [], noCategory: false });
    });
  });

  describe('xóa hàng loạt (bao-hanh-vt-tb.md 28/10 "Xóa")', () => {
    const draft = (id: number): MaintenanceRecord => ({ id, docNo: `BH-${id}`, approvalStatus: 'DuThao' });

    it('toàn Dự thảo: hỏi "Bạn có chắc chắn muốn xóa N bản ghi đã chọn?" rồi xóa đúng các dòng đã chọn', () => {
      service.delete.and.returnValue(of(void 0));
      store.setList([draft(1), draft(2), draft(3)], 3);
      store.setSelectedIds([1, 2]);

      facade.confirmBulkDelete();
      const data = dialog.openDialog.calls.mostRecent().args[1] as { description: string; title: string };
      expect(data.title).toBe('qualityMaintenance.message.deleteTitle');
      expect(data.description).toBe('qualityMaintenance.message.bulkDeleteConfirm');
      pressConfirm();

      expect(service.delete.calls.allArgs()).toEqual([[1], [2]]);
      expect(toastService.success).toHaveBeenCalledWith('qualityMaintenance.message.deleteSuccess');
      expect(store.getSelectedIds()).toEqual([]);
    });

    it('chọn đúng 1 dòng: dùng câu "…xóa bản ghi đã chọn?" (không có số lượng)', () => {
      store.setList([draft(1), draft(2)], 2);
      store.setSelectedIds([2]);

      facade.confirmBulkDelete();

      const data = dialog.openDialog.calls.mostRecent().args[1] as { description: string };
      expect(data.description).toBe('qualityMaintenance.message.deleteConfirm');
    });

    it('trong các dòng chọn có dòng KHÔNG phải Dự thảo: báo "Chỉ được xóa bản ghi ở trạng thái Dự thảo.", KHÔNG xóa dòng nào', () => {
      store.setList([draft(1), draft(2), { ...pending, id: 3 }], 3);
      store.setSelectedIds([1, 2, 3]);

      facade.confirmBulkDelete();

      expect(toastService.warn).toHaveBeenCalledOnceWith('qualityMaintenance.message.bulkDeleteOnlyDraft');
      expect(dialog.openDialog).not.toHaveBeenCalled();
      expect(service.delete).not.toHaveBeenCalled();
    });

    it('chưa chọn dòng nào: báo "Vui lòng chọn ít nhất một bản ghi Dự thảo.", không mở hộp xác nhận', () => {
      store.setList([draft(1)], 1);
      store.setSelectedIds([]);

      facade.confirmBulkDelete();

      expect(toastService.warn).toHaveBeenCalledOnceWith('qualityMaintenance.message.bulkDeleteNoSelection');
      expect(dialog.openDialog).not.toHaveBeenCalled();
      expect(service.delete).not.toHaveBeenCalled();
    });
  });

  describe('xuất danh sách', () => {
    it('gửi bộ lọc đang áp dụng kèm serviceType của tab rồi lưu file', () => {
      const blob = new Blob(['x']);
      service.exportList.and.returnValue(of(blob));
      const save = spyOn(facade as unknown as { saveBlob: (b: Blob, n: string) => void }, 'saveBlob');
      facade.init();
      facade.search({ keyword: 'SN-01' });

      facade.exportList();

      expect(service.exportList).toHaveBeenCalledWith(
        jasmine.objectContaining({ keyword: 'SN-01', serviceType: maintenanceTab('bao-hanh').serviceType }),
      );
      expect(save).toHaveBeenCalledWith(blob, 'Danh-sach-bao-hanh-vat-tu-thiet-bi.xlsx');
      expect(store.getLoading()).toBeFalse();
    });

    it('xuất lỗi thì tắt loading, không lưu file', () => {
      service.exportList.and.returnValue(throwError(() => new Error('500')));
      const save = spyOn(facade as unknown as { saveBlob: (b: Blob, n: string) => void }, 'saveBlob');

      facade.exportList();

      expect(save).not.toHaveBeenCalled();
      expect(store.getLoading()).toBeFalse();
    });
  });
});
