import { HttpErrorResponse } from '@angular/common/http';
import type { ComponentFixture } from '@angular/core/testing';
import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { of, throwError } from 'rxjs';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import type { LocationNode } from '../../constants/preservation-location.util';
import type {
  PreservationBook,
  PreservationBookFormDialogData,
  PreservationContractOption,
  PreservationLog,
  PreservationLogDialogData,
} from '../../dto/preservation-book.dto';
import { PreservationBookService } from '../../services/preservation-book.service';
import { PreservationSignDialogComponent } from '../preservation-sign-dialog/preservation-sign-dialog.component';
import { PreservationBookFormDialogComponent, preservationGoodsKind } from './preservation-book-form-dialog.component';

describe('PreservationBookFormDialogComponent — logic của trang chi tiết (bỏ template)', () => {
  let service: jasmine.SpyObj<PreservationBookService>;
  let optionService: jasmine.SpyObj<QualityOptionService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let toast: jasmine.SpyObj<ToastService>;
  let fixture: ComponentFixture<PreservationBookFormDialogComponent>;

  /** Dòng hợp đồng đã gắn Loại hàng + Tên hàng — chọn thì tự điền và khóa hai ô. */
  const rice: PreservationContractOption = {
    key: 'HD01|11',
    label: 'HD01 · Gạo tẻ',
    contractNo: 'HD01',
    goodsCategoryId: 1,
    goodsCategoryName: 'Lương thực',
    goodsId: 11,
    goodsName: 'Gạo tẻ',
    manufactureYear: 2025,
    origin: 'Việt Nam',
    cropSeason: 'Đông Xuân',
    uom: 'kg',
  };
  const salt: PreservationContractOption = {
    key: 'HD03|21',
    label: 'HD03 · Muối ăn',
    contractNo: 'HD03',
    goodsCategoryId: 2,
    goodsCategoryName: 'Muối',
    goodsId: 21,
    goodsName: 'Muối ăn',
    manufactureYear: 2024,
    origin: 'Ninh Thuận',
    cropSeason: null,
    uom: 'Tấn',
  };
  /** Hợp đồng gắn loại hàng + hàng ĐÃ HẾT HIỆU LỰC: danh mục (chỉ trả mục hiệu lực) không còn liệt kê cả hai. */
  const retired: PreservationContractOption = {
    key: 'HD04|31',
    label: 'HD04 · Hàng cũ',
    contractNo: 'HD04',
    goodsCategoryId: 9,
    goodsCategoryName: 'Loại cũ',
    goodsId: 31,
    goodsName: 'Hàng cũ',
    uom: null,
  };
  /** Dòng hợp đồng CHƯA gắn loại hàng — hai ô mở khóa để người dùng tự chọn. */
  const unmapped: PreservationContractOption = {
    key: 'HD02|',
    label: 'HD02',
    contractNo: 'HD02',
    goodsCategoryId: null,
    goodsId: null,
    goodsName: null,
  };

  const savedBook: PreservationBook = {
    id: 7,
    bookNo: 'STD-0001',
    approvalStatus: 'DuThao',
    contractNo: 'HD01',
    goodsCategoryId: 1,
    goodsId: 11,
    goodsName: 'Gạo tẻ',
    warehouseId: 40,
    keeper: 'Nguyễn Văn A',
    qty: 10,
    manufactureYear: 2025,
    origin: 'Việt Nam',
    cropSeason: 'Đông Xuân',
  };

  const leafNode = { key: '40', label: 'Ngăn 113', data: { id: 40, level: 'COMPARTMENT' }, selectable: true } as LocationNode;

  function create(data: PreservationBookFormDialogData): PreservationBookFormDialogComponent {
    // Một test có thể dựng lại màn nhiều lần (vd. thử nhiều trạng thái sổ) nên phải đặt lại TestBed trước.
    TestBed.resetTestingModule();
    service = jasmine.createSpyObj<PreservationBookService>('PreservationBookService', [
      'contracts',
      'clusterSource',
      'logs',
      'stockInfo',
      'save',
      'signLog',
    ]);
    service.contracts.and.returnValue(of([rice, unmapped, salt, retired]));
    service.clusterSource.and.returnValue(of({ categories: [], assignments: new Map<string, string>() }));
    service.logs.and.returnValue(of([]));
    service.stockInfo.and.returnValue(of({ keeper: 'Nguyễn Văn A', keeperPosition: 'Thủ kho', qty: 5 }));
    service.save.and.returnValue(of({ ...savedBook, id: 9, bookNo: 'STD-0009' }));
    service.signLog.and.returnValue(of({ id: 3 }));

    optionService = jasmine.createSpyObj<QualityOptionService>('QualityOptionService', [
      'goodsCategories',
      'warehouseTree',
      'domainOptions',
      'goodsOptions',
    ]);
    optionService.goodsCategories.and.returnValue(
      of([
        { value: 1, label: 'Lương thực' },
        { value: 2, label: 'Muối' },
      ]),
    );
    optionService.warehouseTree.and.returnValue(of([]));
    optionService.domainOptions.and.returnValue(of([]));
    optionService.goodsOptions.and.callFake((categoryId?: number | null) =>
      of(
        categoryId === 1
          ? [{ value: 11, label: 'Gạo tẻ' }]
          : categoryId === 2
            ? [{ value: 21, label: 'Muối ăn' }]
            : [],
      ),
    );

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['confirm']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        { provide: PreservationBookService, useValue: service },
        { provide: QualityOptionService, useValue: optionService },
        { provide: CommonDialogService, useValue: dialog },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(PreservationBookFormDialogComponent, { set: { template: '', imports: [] } });
    fixture = TestBed.createComponent(PreservationBookFormDialogComponent);
    fixture.componentRef.setInput('data', data);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const createNew = () => create({ mode: 'add' });
  const createEdit = () => create({ mode: 'edit', editData: savedBook });

  /** Điền đủ các ô bắt buộc của bìa như người dùng thật: chọn hợp đồng (tự điền Loại hàng/Tên hàng) rồi vị trí kho. */
  function fillValidBook(cmp: PreservationBookFormDialogComponent): void {
    cmp.form.controls.contractKey.setValue(rice.key);
    cmp.handleLocationSelect(leafNode);
    cmp.form.controls.qty.setValue(10);
  }

  describe('Số lượng (tester 16/10: bắt buộc, > 0)', () => {
    it('để trống → "bắt buộc"; 0 và số âm → "phải lớn hơn 0"; số dương hợp lệ', () => {
      const cmp = createNew();
      const qty = cmp.form.controls.qty;

      expect(qty.errors).toEqual({ required: true });
      for (const bad of [0, -50, -0.001]) {
        qty.setValue(bad);
        expect(qty.errors).toEqual({ positive: true });
      }
      for (const good of [0.001, 12.5, 50]) {
        qty.setValue(good);
        expect(qty.errors).toBeNull();
      }
    });

    it('Lưu với số lượng -50: bị chặn, dải đầu form báo "lớn hơn 0", KHÔNG gọi API lưu, không bật toast', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      cmp.form.controls.qty.setValue(-50);

      cmp.handleSave();

      expect(service.save).not.toHaveBeenCalled();
      expect(cmp.form.controls.qty.errors).toEqual({ positive: true });
      expect(cmp.formError()).toBe('qualityPreservationBook.message.qtyPositive');
      expect(toast.warn).not.toHaveBeenCalled();
    });

    it('Lưu và gửi duyệt với số lượng trống: cũng bị chặn, dải đầu form báo "Vui lòng nhập Số lượng."', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      cmp.form.controls.qty.setValue(null);

      cmp.handleSaveAndSubmit();

      expect(service.save).not.toHaveBeenCalled();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.qty');
    });

    it('số lượng hợp lệ thì lưu bình thường', () => {
      const cmp = createNew();
      fillValidBook(cmp);

      cmp.handleSave();

      expect(service.save).toHaveBeenCalledTimes(1);
      expect(service.save.calls.mostRecent().args[0].qty).toBe(10);
    });

    it('tester 21/10: gõ "-" vào ô bị chặn ngay (không chờ Lưu mới báo lỗi); chữ số gõ bình thường', () => {
      const cmp = createNew();
      const minus = new KeyboardEvent('keydown', { key: '-', cancelable: true });
      const digit = new KeyboardEvent('keydown', { key: '1', cancelable: true });

      cmp.handleQtyKeydown(minus);
      cmp.handleQtyKeydown(digit);

      expect(minus.defaultPrevented).toBeTrue();
      expect(digit.defaultPrevented).toBeFalse();
    });
  });

  describe('Validate khi Lưu (So-bao-quan.md dòng 134; tester TC_QLCL_STDBQ_0140/0123): dải đầu form, dừng ở lỗi đầu tiên', () => {
    it('form trống: chặn Lưu, dải đầu form chỉ báo lỗi ĐẦU TIÊN theo thứ tự md — Đơn vị / vị trí lưu kho', () => {
      const cmp = createNew();

      cmp.handleSave();

      expect(service.save).not.toHaveBeenCalled();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.location');
      // Không đánh dấu "đã chạm" hàng loạt: lỗi không hiện đồng thời dưới từng ô.
      expect(cmp.form.controls.contractKey.touched).toBeFalse();
      expect(cmp.form.controls.qty.touched).toBeFalse();
    });

    it('thứ tự md: Đơn vị/vị trí → Số hợp đồng → Loại hàng → Tên hàng → Số lượng → Họ và tên thủ kho', () => {
      const cmp = createNew();
      cmp.handleLocationSelect(leafNode);
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.contract');

      cmp.form.controls.contractKey.setValue(unmapped.key);
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.goodsCategory');

      cmp.form.controls.goodsCategoryId.setValue(1);
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.goodsName');

      cmp.form.controls.goodsId.setValue(11);
      // Chọn kho tự điền Số lượng theo tồn kho (mock trả 5) — xóa đi để thấy lỗi Số lượng.
      cmp.form.controls.qty.setValue(null);
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.qty');

      cmp.form.controls.qty.setValue(10);
      cmp.form.patchValue({ keeper: '' }, { emitEvent: false });
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.keeper');
      expect(service.save).not.toHaveBeenCalled();
    });

    it('Nhà kho chưa khai thủ kho: ô thủ kho khóa nên Validators không tính — vẫn chặn Lưu, báo "Họ và tên thủ kho"', () => {
      const cmp = create({ mode: 'add' });
      service.stockInfo.and.returnValue(of({ keeper: '', keeperPosition: '', qty: undefined }));
      fillValidBook(cmp);

      cmp.handleSave();

      expect(cmp.keeperMissing()).toBeTrue();
      expect(cmp.formError()).toBe('qualityPreservationBook.validate.keeper');
      expect(service.save).not.toHaveBeenCalled();
    });

    it('khoảng Thời gian nhập bị ngược: chặn Lưu, báo ở dải đầu form (không toast)', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      cmp.form.controls.importFromDate.setValue(new Date(2026, 9, 20));
      cmp.form.controls.importToDate.setValue(new Date(2026, 9, 10));

      cmp.handleSave();

      expect(cmp.formError()).toBe('qualityPreservationBook.message.importPeriodInvalid');
      expect(toast.warn).not.toHaveBeenCalled();
      expect(service.save).not.toHaveBeenCalled();
    });

    it('sửa xong rồi Lưu lại: dải lỗi biến mất, sổ được lưu', () => {
      const cmp = createNew();
      cmp.handleSave();
      expect(service.save).not.toHaveBeenCalled();

      fillValidBook(cmp);
      cmp.handleSave();

      expect(cmp.formError()).toBeNull();
      expect(service.save).toHaveBeenCalledTimes(1);
    });

    it('lỗi backend lần trước được thay bằng lỗi validate của lần Lưu sau', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      service.save.and.returnValue(throwError(() => new SilentHttpError(new HttpErrorResponse({ status: 0 }))));
      cmp.handleSave();
      expect(cmp.formError()).toBe('qualityPreservationBook.message.saveFailed');

      cmp.form.controls.qty.setValue(null);
      cmp.handleSave();

      expect(cmp.formError()).toBe('qualityPreservationBook.validate.qty');
    });

    it('backend từ chối (vd đã có sổ hiệu lực cho lô + mặt hàng): nguyên văn câu của backend hiện trong dải đầu form, không bung toast', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      const message =
        'Đã tồn tại sổ hiệu lực cho lô/ngăn/kho và mặt hàng này. Mỗi lô chỉ có 01 sổ hiệu lực cho 01 mặt hàng — vui lòng đóng sổ cũ trước.';
      service.save.and.returnValue(
        throwError(() => new SilentHttpError(new HttpErrorResponse({ status: 400, error: { message } }))),
      );

      cmp.handleSave();

      expect(cmp.formError()).toBe(message);
      expect(cmp.submitting()).toBeFalse();
      expect(toast.error).not.toHaveBeenCalled();
      expect(toast.warn).not.toHaveBeenCalled();
    });

    it('lỗi không phải kiểu "đã giấu toast" (vd 401 để interceptor làm mới token): không đụng vào dải thông báo', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      service.save.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));

      cmp.handleSave();

      expect(cmp.formError()).toBeNull();
      expect(cmp.submitting()).toBeFalse();
    });

    it('lỗi backend không có nội dung (mất mạng…): dải đầu form dùng câu chung thay vì để trống', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      service.save.and.returnValue(throwError(() => new SilentHttpError(new HttpErrorResponse({ status: 0 }))));

      cmp.handleSave();

      expect(cmp.formError()).toBe('qualityPreservationBook.message.saveFailed');
    });

    it('"Lưu và gửi duyệt" validate giống Lưu', () => {
      const cmp = createNew();

      cmp.handleSaveAndSubmit();

      expect(cmp.formError()).toBe('qualityPreservationBook.validate.location');
      expect(service.save).not.toHaveBeenCalled();
    });
  });

  describe('toolbar màn Xem — Đóng sổ / Mở lại sổ (md dòng 146-147, 241-242)', () => {
    const approved = (patch: Partial<PreservationBook>) =>
      create({ mode: 'view', editData: { ...savedBook, approvalStatus: 'DaDuyet', ...patch } });

    it('Đã duyệt + Đã mở: có "Đóng sổ", không có "Mở lại sổ"', () => {
      const cmp = approved({ logStatus: 'da-mo' });

      expect(cmp.canCloseBook()).toBeTrue();
      expect(cmp.canReopenBook()).toBeFalse();
    });

    it('Đã duyệt + Đã đóng: có "Mở lại sổ", không có "Đóng sổ"', () => {
      const cmp = approved({ logStatus: 'da-dong', reopenBlocked: false });

      expect(cmp.canReopenBook()).toBeTrue();
      expect(cmp.canCloseBook()).toBeFalse();
    });

    it('Đã đóng nhưng đã có sổ hiệu lực khác cho cùng lô + mặt hàng: ẨN "Mở lại sổ"', () => {
      const cmp = approved({ logStatus: 'da-dong', reopenBlocked: true });

      expect(cmp.canReopenBook()).toBeFalse();
      expect(cmp.canCloseBook()).toBeFalse();
    });

    it('Dự thảo / Chờ duyệt / Từ chối: không có nút nào trong hai nút này', () => {
      for (const approvalStatus of ['DuThao', 'ChoDuyet', 'TuChoi'] as const) {
        const cmp = create({ mode: 'view', editData: { ...savedBook, approvalStatus, logStatus: 'chua-mo' } });

        expect(cmp.canCloseBook()).toBeFalse();
        expect(cmp.canReopenBook()).toBeFalse();
      }
    });

    it('chỉ có ở màn Xem — Thêm mới / Sửa không có Đóng sổ, Mở lại sổ', () => {
      expect(createNew().canCloseBook()).toBeFalse();
      expect(createEdit().canCloseBook()).toBeFalse();
      expect(createEdit().canReopenBook()).toBeFalse();
    });

    it('bấm "Đóng sổ" phát closeRequested kèm sổ đang xem; "Mở lại sổ" phát reopenRequested', () => {
      const closeSpy = jasmine.createSpy('close');
      const reopenSpy = jasmine.createSpy('reopen');
      const cmp = approved({ logStatus: 'da-mo' });
      cmp.closeRequested.subscribe(closeSpy);
      cmp.reopenRequested.subscribe(reopenSpy);

      cmp.handleRequestClose();
      expect(closeSpy).toHaveBeenCalledOnceWith(jasmine.objectContaining({ id: 7, logStatus: 'da-mo' }));
      expect(reopenSpy).not.toHaveBeenCalled();

      fixture.componentRef.setInput('data', {
        mode: 'view',
        editData: { ...savedBook, approvalStatus: 'DaDuyet', logStatus: 'da-dong' },
      });
      fixture.detectChanges();
      cmp.handleRequestReopen();
      expect(reopenSpy).toHaveBeenCalledOnceWith(jasmine.objectContaining({ id: 7, logStatus: 'da-dong' }));
    });

    it('sau khi đóng sổ facade đẩy bản ghi mới vào `data`: nút tự đổi từ "Đóng sổ" sang "Mở lại sổ"', () => {
      const cmp = approved({ logStatus: 'da-mo' });
      expect(cmp.canCloseBook()).toBeTrue();

      fixture.componentRef.setInput('data', {
        mode: 'view',
        editData: { ...savedBook, approvalStatus: 'DaDuyet', logStatus: 'da-dong', reopenBlocked: false },
      });
      fixture.detectChanges();

      expect(cmp.canCloseBook()).toBeFalse();
      expect(cmp.canReopenBook()).toBeTrue();
    });

    it('nút không phát sự kiện khi chưa đủ điều kiện (bấm nhầm qua phím tắt…)', () => {
      const closeSpy = jasmine.createSpy('close');
      const cmp = create({ mode: 'view', editData: { ...savedBook, approvalStatus: 'DaDuyet', logStatus: 'da-dong' } });
      cmp.closeRequested.subscribe(closeSpy);

      cmp.handleRequestClose();

      expect(closeSpy).not.toHaveBeenCalled();
    });
  });

  describe('Số hợp đồng — bấm × (tester 16/10)', () => {
    it('chưa chọn hợp đồng: Loại hàng + Tên hàng trống và KHÓA (đặc tả: khóa, không chọn/nhập tay)', () => {
      const cmp = createNew();

      expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
      expect(cmp.form.getRawValue().goodsCategoryId).toBeNull();
    });

    it('chọn hợp đồng: tự điền + khóa Loại hàng, Tên hàng, và 3 ô tách Mùa vụ / Năm SX / Xuất xứ', () => {
      const cmp = createNew();

      cmp.form.controls.contractKey.setValue(rice.key);

      expect(cmp.form.getRawValue().goodsCategoryId).toBe(1);
      expect(cmp.form.getRawValue().goodsId).toBe(11);
      expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
      expect(cmp.goodsDetailInfo()).toEqual(
        jasmine.objectContaining({ manufactureYear: 2025, origin: 'Việt Nam', cropSeason: 'Đông Xuân' }),
      );
    });

    it('bấm ×: Loại hàng, Tên hàng, Mùa vụ, Năm SX, Xuất xứ về TRỐNG cùng lúc; hai combobox vẫn khóa, không bị mở khóa', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(null);

      expect(cmp.form.getRawValue().goodsCategoryId).toBeNull();
      expect(cmp.form.getRawValue().goodsId).toBeNull();
      expect(cmp.goodsOptions()).toEqual([]);
      expect(cmp.goodsDetailInfo()).toEqual({ brokenRatio: null, manufactureYear: null, origin: null, cropSeason: null });
      expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
    });

    it('sổ đã lưu: bấm × thì 3 ô tách KHÔNG mượn lại giá trị đã lưu của sổ (trước đây vẫn giữ Năm SX/Xuất xứ/Mùa vụ)', () => {
      const cmp = createEdit();
      expect(cmp.goodsDetailInfo().manufactureYear).toBe(2025);

      cmp.form.controls.contractKey.setValue(null);

      expect(cmp.goodsDetailInfo()).toEqual({ brokenRatio: null, manufactureYear: null, origin: null, cropSeason: null });
      expect(cmp.form.getRawValue().goodsId).toBeNull();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
    });

    it('đổi sang hợp đồng khác: dữ liệu đổi theo hợp đồng mới, không lẫn của hợp đồng cũ', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(salt.key);

      expect(cmp.form.getRawValue().goodsCategoryId).toBe(2);
      expect(cmp.form.getRawValue().goodsId).toBe(21);
      expect(cmp.goodsDetailInfo()).toEqual(
        jasmine.objectContaining({ manufactureYear: 2024, origin: 'Ninh Thuận', cropSeason: null }),
      );
    });

    it('đổi sang dòng hợp đồng CHƯA gắn loại hàng: bỏ dữ liệu cũ và mở khóa để người dùng tự chọn', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(unmapped.key);

      expect(cmp.form.getRawValue().goodsCategoryId).toBeNull();
      expect(cmp.form.getRawValue().goodsId).toBeNull();
      expect(cmp.form.controls.goodsCategoryId.enabled).toBeTrue();
      expect(cmp.form.controls.goodsId.enabled).toBeTrue();
    });
  });

  describe('Nút quay lại (<<) khi có thay đổi chưa lưu (tester 16/10)', () => {
    it('chưa nhập gì: thoát thẳng, KHÔNG hỏi', () => {
      const cmp = createNew();
      const cancelled = jasmine.createSpy('cancelled');
      cmp.cancelled.subscribe(cancelled);

      cmp.handleBack();

      expect(feedback.confirm).not.toHaveBeenCalled();
      expect(cancelled).toHaveBeenCalledTimes(1);
    });

    it('đã nhập dữ liệu: hỏi "Dữ liệu chưa được lưu…" với nút [Ở lại]/[Rời khỏi]; chưa thoát cho tới khi bấm Rời khỏi', () => {
      const cmp = createNew();
      const cancelled = jasmine.createSpy('cancelled');
      cmp.cancelled.subscribe(cancelled);
      cmp.form.controls.qty.setValue(10);
      cmp.form.controls.qty.markAsDirty();

      cmp.handleBack();

      expect(cancelled).not.toHaveBeenCalled();
      const config = feedback.confirm.calls.mostRecent().args[0];
      expect(config.descriptionKey).toBe('qualityPreservationBook.message.leaveConfirm');
      expect(config.btnCancelLabel).toBe('qualityPreservationBook.action.stay');
      expect(config.btnConfirmLabel).toBe('qualityPreservationBook.action.leave');
      config.onConfirm();
      expect(cancelled).toHaveBeenCalledTimes(1);
    });

    it('Sửa: có thay đổi chưa lưu thì << cũng hỏi', () => {
      const cmp = createEdit();
      cmp.form.controls.uom.setValue('kg');
      cmp.form.controls.uom.markAsDirty();

      cmp.handleBack();

      expect(feedback.confirm).toHaveBeenCalledTimes(1);
    });

    it('chỉ chọn vị trí lưu kho (cây không phải form control) cũng tính là đã sửa', () => {
      const cmp = createNew();

      cmp.handleLocationSelect(leafNode);
      cmp.handleBack();

      expect(feedback.confirm).toHaveBeenCalledTimes(1);
    });

    it('bug 26/10: Thêm mới / Sửa không thêm được ghi chép (chỉ ở màn Xem sổ Đã mở)', () => {
      expect(createEdit().canAddLog()).toBeFalse();
    });

    it('ghi chép đã lưu, không sửa gì: không hỏi', () => {
      const cmp = createEdit();
      cmp.logs.set([{ id: 5 } as PreservationLog]);

      cmp.handleBack();

      expect(feedback.confirm).not.toHaveBeenCalled();
    });

    it('màn Xem (không sửa được gì): thoát thẳng', () => {
      const cmp = create({ mode: 'view', editData: savedBook });
      const cancelled = jasmine.createSpy('cancelled');
      cmp.cancelled.subscribe(cancelled);

      cmp.handleBack();

      expect(feedback.confirm).not.toHaveBeenCalled();
      expect(cancelled).toHaveBeenCalledTimes(1);
    });

    it('vừa Lưu xong rồi bấm <<: không hỏi (dữ liệu đã nằm trên server)', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      cmp.handleSave();
      expect(service.save).toHaveBeenCalledTimes(1);

      cmp.handleBack();

      expect(feedback.confirm).not.toHaveBeenCalled();
    });
  });

  describe('Nút Hủy (So-bao-quan.md dòng 132; tester TC_QLCL_STDBQ_0110)', () => {
    it('Thêm mới: Hủy làm mới form (không lưu), VẪN ở màn Thêm mới — không về danh sách', () => {
      const cmp = createNew();
      const cancelled = jasmine.createSpy('cancelled');
      cmp.cancelled.subscribe(cancelled);
      fillValidBook(cmp);
      cmp.handleSave();
      service.save.calls.reset();
      cmp.formError.set('lỗi cũ');

      cmp.handleCancel();

      expect(cancelled).not.toHaveBeenCalled();
      expect(feedback.confirm).not.toHaveBeenCalled();
      expect(service.save).not.toHaveBeenCalled();
      expect(cmp.formError()).toBeNull();
    });

    it('Thêm mới: các ô đã nhập về trống', () => {
      const cmp = createNew();
      fillValidBook(cmp);

      cmp.handleCancel();

      const raw = cmp.form.getRawValue();
      expect(raw.contractKey).toBeNull();
      expect(raw.locationId).toBeNull();
      expect(raw.qty).toBeNull();
      expect(raw.goodsCategoryId).toBeNull();
      expect(cmp.locationNode()).toBeNull();
      expect(cmp.contractLine()).toBeNull();
      expect(cmp.mode()).toBe('add');
    });

    it('Chỉnh sửa: Hủy bỏ thay đổi, về màn Xem với dữ liệu đã lưu (không lưu)', () => {
      const cmp = createEdit();
      cmp.form.controls.qty.setValue(99);
      cmp.form.controls.qty.markAsDirty();

      cmp.handleCancel();

      expect(cmp.mode()).toBe('view');
      expect(cmp.form.getRawValue().qty).toBe(10);
      expect(cmp.form.disabled).toBeTrue();
      expect(service.save).not.toHaveBeenCalled();
    });
  });

  describe('Đơn vị tính tự điền (tester 16/10: ô luôn trống)', () => {
    it('chọn hợp đồng có đơn vị tính: điền "kg" và KHÓA ô', () => {
      const cmp = createNew();

      cmp.form.controls.contractKey.setValue(rice.key);

      expect(cmp.form.getRawValue().uom).toBe('kg');
      expect(cmp.form.controls.uom.disabled).toBeTrue();
    });

    it('đổi sang hợp đồng khác: đơn vị đổi theo (kg → Tấn)', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(salt.key);

      expect(cmp.form.getRawValue().uom).toBe('Tấn');
      expect(cmp.form.controls.uom.disabled).toBeTrue();
    });

    it('bấm ×: xóa đơn vị đã tự điền và mở ô', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(null);

      expect(cmp.form.getRawValue().uom).toBe('');
      expect(cmp.form.controls.uom.enabled).toBeTrue();
    });

    it('đổi sang dòng hợp đồng KHÔNG có đơn vị: xóa đơn vị tự điền cũ, mở ô cho nhập tay', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(rice.key);

      cmp.form.controls.contractKey.setValue(unmapped.key);

      expect(cmp.form.getRawValue().uom).toBe('');
      expect(cmp.form.controls.uom.enabled).toBeTrue();
    });

    it('đơn vị người dùng TỰ NHẬP (hợp đồng không có đơn vị) không bị xóa khi bỏ chọn hợp đồng', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(unmapped.key);
      cmp.form.controls.uom.setValue('bao');

      cmp.form.controls.contractKey.setValue(null);

      expect(cmp.form.getRawValue().uom).toBe('bao');
    });

    it('mở lại sổ đã lưu mà đơn vị còn trống: điền theo hợp đồng của sổ và khóa', () => {
      const cmp = create({ mode: 'edit', editData: { ...savedBook, uom: null } });

      expect(cmp.form.getRawValue().uom).toBe('kg');
      expect(cmp.form.controls.uom.disabled).toBeTrue();
    });

    it('mở lại sổ đã nhập đơn vị khác với hợp đồng: giữ nguyên và vẫn sửa được', () => {
      const cmp = create({ mode: 'edit', editData: { ...savedBook, uom: 'bao' } });

      expect(cmp.form.getRawValue().uom).toBe('bao');
      expect(cmp.form.controls.uom.enabled).toBeTrue();
    });

    it('màn Xem: hiện đơn vị đã lưu của sổ (khóa như mọi ô)', () => {
      const cmp = create({ mode: 'view', editData: { ...savedBook, uom: 'kg' } });

      expect(cmp.form.getRawValue().uom).toBe('kg');
      expect(cmp.form.controls.uom.disabled).toBeTrue();
    });

    it('Lưu: gửi đơn vị lên server; backend tự điền theo mặt hàng thì ô nhận lại giá trị đó sau khi lưu', () => {
      const cmp = createNew();
      fillValidBook(cmp);
      cmp.form.controls.contractKey.setValue(unmapped.key);
      cmp.form.controls.goodsCategoryId.setValue(2);
      cmp.form.controls.goodsId.setValue(21);
      service.save.and.returnValue(of({ ...savedBook, id: 9, bookNo: 'STD-0009', uom: 'Tấn' }));

      cmp.handleSave();

      // FE không biết đơn vị của mặt hàng chọn tay nên gửi trống; backend điền rồi trả lại.
      expect(service.save.calls.mostRecent().args[0].uom).toBeFalsy();
      expect(cmp.form.getRawValue().uom).toBe('Tấn');
    });

    it('chọn vị trí kho có tồn kho: điền đơn vị theo kho khi ô còn trống', () => {
      const cmp = createNew();
      service.stockInfo.and.returnValue(of({ keeper: 'Nguyễn Văn A', uom: 'kg', qty: 5 }));
      cmp.form.controls.contractKey.setValue(unmapped.key);

      cmp.handleLocationSelect(leafNode);

      expect(cmp.form.getRawValue().uom).toBe('kg');
    });
  });

  describe('Hợp đồng chưa map / loại hàng hết hiệu lực (tester 16/10: HĐ-2026-003)', () => {
    it('dòng hợp đồng chưa gắn Loại hàng/Tên hàng: báo rõ lý do bằng cảnh báo và MỞ KHÓA để chọn tay', () => {
      const cmp = createNew();

      cmp.form.controls.contractKey.setValue(unmapped.key);

      expect(toast.warn).toHaveBeenCalledWith('qualityPreservationBook.message.contractGoodsUnmapped');
      expect(cmp.form.controls.goodsCategoryId.enabled).toBeTrue();
      expect(cmp.form.controls.goodsId.enabled).toBeTrue();
    });

    it('dòng hợp đồng đã map đầy đủ: KHÔNG cảnh báo', () => {
      const cmp = createNew();

      cmp.form.controls.contractKey.setValue(rice.key);

      expect(toast.warn).not.toHaveBeenCalled();
    });

    it('loại hàng + hàng của hợp đồng đã hết hiệu lực (danh mục không còn liệt kê): ô vẫn HIỆN đúng tên và khóa, không trống', () => {
      const cmp = createNew();

      cmp.form.controls.contractKey.setValue(retired.key);

      expect(cmp.form.getRawValue().goodsCategoryId).toBe(9);
      expect(cmp.goodsCategoryOptions().find((option) => option.value === 9)?.label).toBe('Loại cũ');
      expect(cmp.form.getRawValue().goodsId).toBe(31);
      expect(cmp.goodsOptions().find((option) => option.value === 31)?.label).toBe('Hàng cũ');
      expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
    });

    it('bỏ chọn hợp đồng thì lựa chọn mượn từ hợp đồng biến mất khỏi danh sách (không rò sang lần chọn sau)', () => {
      const cmp = createNew();
      cmp.form.controls.contractKey.setValue(retired.key);

      cmp.form.controls.contractKey.setValue(null);

      expect(cmp.goodsCategoryOptions().some((option) => option.value === 9)).toBeFalse();
      expect(cmp.goodsOptions()).toEqual([]);
    });

    it('sổ đã lưu có loại hàng hết hiệu lực: mở lại vẫn hiện tên loại (lấy từ chính sổ)', () => {
      const cmp = create({
        mode: 'view',
        editData: { ...savedBook, contractNo: 'HD99', goodsCategoryId: 9, goodsCategoryName: 'Loại cũ', goodsId: 31, goodsName: 'Hàng cũ' },
      });

      expect(cmp.goodsCategoryOptions().find((option) => option.value === 9)?.label).toBe('Loại cũ');
      expect(cmp.goodsOptions().find((option) => option.value === 31)?.label).toBe('Hàng cũ');
    });
  });

  describe('Ký số ghi chép (tester 16/10)', () => {
    const completeLog: PreservationLog = { id: 3, items: [{ isPass: 1 }] };

    it('mở popup "Ký số ghi chép" (chế độ log) chứ không phải PinDialog mang nhãn "Phê duyệt", rồi ký kèm PIN', () => {
      const cmp = createEdit();
      dialog.openDialog.and.returnValue(of('123456'));

      cmp.handleSignLog(completeLog);

      const [component, data] = dialog.openDialog.calls.mostRecent().args;
      expect(component).toBe(PreservationSignDialogComponent);
      expect(data).toEqual({ mode: 'log' });
      expect(service.signLog).toHaveBeenCalledOnceWith(7, 3, '123456');
    });

    it('đóng popup không nhập PIN thì không ký', () => {
      const cmp = createEdit();
      dialog.openDialog.and.returnValue(of(null));

      cmp.handleSignLog(completeLog);

      expect(service.signLog).not.toHaveBeenCalled();
    });
  });

  describe('Người thực hiện của ghi chép (tester 16/10)', () => {
    it('thêm ghi chép: truyền hàm nạp Họ tên + chức danh thủ kho theo nút kho của sổ', () => {
      const cmp = createNew();
      cmp.handleLocationSelect(leafNode);

      cmp.handleAddLog();

      const data = dialog.openDialog.calls.mostRecent().args[1] as PreservationLogDialogData;
      expect(data.mode).toBe('add');
      let loaded: { name?: string | null; position?: string | null } | undefined;
      data.loadPerformer?.().subscribe((info) => {
        loaded = info;
      });
      expect(service.stockInfo).toHaveBeenCalledWith(40);
      expect(loaded).toEqual({ name: 'Nguyễn Văn A', position: 'Thủ kho' });
    });
  });
  describe('bug tester 27/10 — Thêm mới / Xem / Sửa', () => {
    it('Xem văn bản ở Thêm mới: KHÔNG validate, KHÔNG lưu — phát dữ liệu form để mở popup Xem trước (TC_QLCL_STDBQ_0145/0146)', () => {
      const cmp = createNew();
      const drafts: unknown[] = [];
      cmp.draftPreviewRequested.subscribe((payload) => drafts.push(payload));

      cmp.handlePreview();

      expect(service.save).not.toHaveBeenCalled();
      expect(cmp.formError()).toBeNull();
      expect(drafts).toHaveSize(1);
    });

    it('Lưu (Sửa): chuyển sang màn Xem chi tiết, không ở lại màn Cập nhật (TC_QLCL_STDBQ_0142)', () => {
      const cmp = createEdit();

      cmp.handleSave();

      expect(service.save).toHaveBeenCalledTimes(1);
      expect(cmp.mode()).toBe('view');
    });

    it('Tỷ lệ tấm chỉ khi Gạo, Mùa vụ khi Gạo hoặc Thóc — đọc tên Loại hàng, thiếu thì đầu Tên hàng (TC_QLCL_STDBQ_0114)', () => {
      expect(preservationGoodsKind('Lương thực', 'Gạo tẻ - hạt dài')).toBe('GAO');
      expect(preservationGoodsKind(null, 'Thóc tẻ – hạt ngắn – đông xuân – 2026')).toBe('THOC');
      expect(preservationGoodsKind('Gạo', 'Bất kỳ')).toBe('GAO');
      expect(preservationGoodsKind('Muối', 'Muối ăn')).toBeNull();
      expect(preservationGoodsKind(null, null)).toBeNull();
    });

    it('hợp đồng Thóc chưa gắn danh mục: ẨN Tỷ lệ tấm, vẫn hiện Mùa vụ; chưa chọn hợp đồng thì ẩn cả 4 ô tách', () => {
      const cmp = createNew();
      expect(cmp.goodsKind()).toBeNull();
      expect(cmp.hasGoodsName()).toBeFalse();

      cmp.contractOptions.set([{ key: 'HD-2026-002|', label: 'HD-2026-002', contractNo: 'HD-2026-002', goodsCategoryId: null,
        goodsId: null, goodsName: 'Thóc tẻ – hạt ngắn – đông xuân – 2026 – xuất xứ trong nước' }]);
      cmp.form.controls.contractKey.setValue('HD-2026-002|');

      expect(cmp.goodsKind()).toBe('THOC');
      expect(cmp.hasGoodsName()).toBeTrue();
    });

    it('Thêm mới không có badge trạng thái — tiêu đề "Sổ theo dõi bảo quản hàng DTQG" (TC_QLCL_STDBQ_0103)', () => {
      const cmp = createNew();

      expect(cmp.isEdit()).toBeFalse();
      expect(cmp.title).toBe('qualityPreservationBook.form.addTitle');
    });
  });
});
