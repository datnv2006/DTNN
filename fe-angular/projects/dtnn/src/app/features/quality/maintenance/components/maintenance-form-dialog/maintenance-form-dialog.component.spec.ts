import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { QualityNoticeDialogComponent } from '../../../shared/components/notice-dialog/quality-notice-dialog.component';
import { QualityFileDownloadService } from '../../../shared/services/quality-file-download.service';
import { findLocationNode } from '../../../preservation-book/constants/preservation-location.util';
import { QualityOptionService, type WarehouseTreeNode } from '../../../shared/services/quality-option.service';
import type {
  MaintenanceFormDialogData,
  MaintenanceRecord,
  WarrantyContractOption,
  WarrantySubmitChoice,
} from '../../dto/maintenance.dto';
import { MaintenanceFacade } from '../../maintenance.facade';
import { MaintenanceService } from '../../services/maintenance.service';
import { MaintenanceFormDialogComponent } from './maintenance-form-dialog.component';

describe('MaintenanceFormDialogComponent — tab Bảo hành, lỗi tester 21/10 (bỏ template)', () => {
  let service: jasmine.SpyObj<MaintenanceService>;
  let toast: jasmine.SpyObj<ToastService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;

  /** Hợp đồng 2 dòng hàng — tab Bảo hành tự điền theo dòng ĐẦU. */
  const tent: WarrantyContractOption = {
    contractNo: 'HD-01/2026/VTTB',
    contractName: 'Hợp đồng mua sắm máy phát điện dự phòng năm 2026',
    goodsCategoryId: 33,
    goodsId: 26,
    goodsName: 'Nhà bạt cứu sinh',
    manufactureYear: 2025,
    origin: 'Việt Nam',
  };
  const generator: WarrantyContractOption = { ...tent, goodsCategoryId: 34, goodsId: 27, goodsName: 'Máy phát điện' };
  /** Hợp đồng chưa khai dòng hàng. */
  const empty: WarrantyContractOption = { contractNo: 'HD-02/2026/VTTB', goodsId: null, goodsCategoryId: null };

  const wh = (id: number, whLevel: WarehouseTreeNode['whLevel'], name: string, parentId: number | null,
    children: WarehouseTreeNode[] = []): WarehouseTreeNode => ({ id, code: `C${id}`, name, whLevel, parentId, children });
  /** Chi cục 51 → Điểm kho 52 → Nhà kho 53 → (Ngăn 54 có Lô 55 · Ngăn 56 chưa chia lô). */
  const warehouseRoots = (): WarehouseTreeNode[] => [
    wh(51, 'BRANCH', 'Chi cục KV I', null, [
      wh(52, 'SITE', 'Điểm kho Phúc Lý', 51, [
        wh(53, 'BUILDING', 'Nhà kho A2', 52, [
          wh(54, 'COMPARTMENT', 'Ngăn 113', 53, [wh(55, 'LOT', 'Lô 01', 54)]),
          wh(56, 'COMPARTMENT', 'Ngăn 114', 53),
        ]),
      ]),
    ]),
  ];

  function create(data: MaintenanceFormDialogData, facadeStub: Record<string, unknown> = {}): MaintenanceFormDialogComponent {
    service = jasmine.createSpyObj<MaintenanceService>('MaintenanceService', [
      'warrantyContracts',
      'attachments',
      'warehouseKeeper',
      'save',
      'syncAttachments',
      'warrantyStock',
    ]);
    service.warrantyContracts.and.returnValue(of([tent, generator, empty]));
    service.attachments.and.returnValue(of([]));
    service.warehouseKeeper.and.returnValue(of(null));
    service.save.and.returnValue(of({ id: 5 } as MaintenanceRecord));
    service.syncAttachments.and.returnValue(of(null));
    service.warrantyStock.and.returnValue(of(null));

    const optionService = jasmine.createSpyObj<QualityOptionService>('QualityOptionService', [
      'goodsCategories',
      'warehouseTree',
      'domainOptions',
      'goodsOptions',
    ]);
    optionService.goodsCategories.and.returnValue(of([]));
    optionService.warehouseTree.and.returnValue(of(warehouseRoots()));
    optionService.domainOptions.and.returnValue(of([]));
    optionService.goodsOptions.and.returnValue(of([]));

    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));

    TestBed.configureTestingModule({
      providers: [
        { provide: MaintenanceService, useValue: service },
        { provide: QualityOptionService, useValue: optionService },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
        { provide: QualityFileDownloadService, useValue: jasmine.createSpyObj('QualityFileDownloadService', ['open']) },
        { provide: MaintenanceFacade, useValue: facadeStub },
      ],
    });
    TestBed.overrideComponent(MaintenanceFormDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(MaintenanceFormDialogComponent);
    fixture.componentRef.setInput('data', data);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  /** Popup "Thông báo" gần nhất — trả câu báo, `null` nếu chưa mở popup nào. */
  function noticeMessage(): string | null {
    const call = dialog.openDialog.calls.mostRecent();
    if (!call || call.args[0] !== QualityNoticeDialogComponent) {
      return null;
    }
    return (call.args[1] as { message: string }).message;
  }

  /** Chọn 1 nút trên ô cây "Đơn vị/vị trí lưu kho" như người dùng bấm. */
  function pickLocation(cmp: MaintenanceFormDialogComponent, id: number): void {
    cmp.handleLocationSelect(findLocationNode(cmp.locationNodes(), id));
  }

  /** Điền đủ ô bắt buộc trừ Số hợp đồng / hàng — vị trí đến Lô 55, Kiểu quản lý serial 2 + Số serial tổng. */
  function fillRequiredExceptContract(cmp: MaintenanceFormDialogComponent): void {
    cmp.form.controls.serialType.setValue('2');
    cmp.form.patchValue(
      {
        serialNo: 'SN-TONG-01',
        siteId: 52,
        buildingId: 53,
        compartmentId: 54,
        lotId: 55,
        warrantyType: 'DINH_KY',
        providerOrg: 'Công ty A',
        providerAddress: 'Hà Nội',
        defectDesc: 'Lỗi',
        resultDesc: 'Đã sửa',
      },
      { emitEvent: false },
    );
  }

  it('lỗi 5: Thêm mới — Loại vật tư thiết bị và Tên hàng KHÓA ngay từ đầu, chưa chọn hợp đồng', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });

    expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
    expect(cmp.form.controls.goodsId.disabled).toBeTrue();
  });

  it('lỗi 1: Tên hàng không còn là trường bắt buộc ở tab Bảo hành', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });
    cmp.form.controls.goodsId.enable({ emitEvent: false });
    cmp.form.controls.goodsId.setValue(null);

    expect(cmp.form.controls.goodsId.errors).toBeNull();
  });

  it('lỗi 2 + 5: chọn hợp đồng nhiều dòng hàng → tự điền theo dòng đầu, 2 ô vẫn khóa', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });

    cmp.form.controls.contractNo.setValue(tent.contractNo);

    expect(cmp.form.controls.goodsCategoryId.value).toBe(33);
    expect(cmp.form.controls.goodsId.value).toBe(26);
    expect(cmp.form.controls.goodsCategoryId.disabled).toBeTrue();
    expect(cmp.form.controls.goodsId.disabled).toBeTrue();
  });

  it('hợp đồng không có dòng hàng: Lưu bị chặn, báo "Không xác định được…" theo đặc tả, không gọi API', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });
    fillRequiredExceptContract(cmp);
    cmp.form.controls.contractNo.setValue(empty.contractNo);

    cmp.handleSubmit();

    expect(noticeMessage()).toBe('qualityMaintenance.message.goodsUnresolved');
    expect(service.save).not.toHaveBeenCalled();
  });

  it('lỗi 7: Từ ngày sau Đến ngày → báo lệch và chặn Lưu; sửa lại đúng thứ tự thì lưu được', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });
    fillRequiredExceptContract(cmp);
    cmp.form.controls.contractNo.setValue(tent.contractNo);
    cmp.form.controls.serviceFromDate.setValue(new Date(2026, 9, 21));
    cmp.form.controls.serviceToDate.setValue(new Date(2026, 9, 20));

    expect(cmp.serviceRangeReversed()).toBeTrue();
    cmp.handleSubmit();
    expect(toast.warn).toHaveBeenCalledWith('qualityMaintenance.message.serviceRangeInvalid');
    expect(service.save).not.toHaveBeenCalled();

    cmp.form.controls.serviceToDate.setValue(new Date(2026, 9, 21));
    expect(cmp.serviceRangeReversed()).toBeFalse();
    cmp.handleSubmit();
    expect(service.save).toHaveBeenCalledTimes(1);
    expect(service.save.calls.mostRecent().args[0].goodsId).toBe(26);
  });

  it('bug 26/10: Ngày nhập KHÓA ở Thêm mới', () => {
    expect(create({ mode: 'add', tab: 'bao-hanh' }).form.controls.importDate.disabled).toBeTrue();
  });

  it('bug 26/10: Sửa hồ sơ — Ngày nhập vẫn khóa, hiện và giữ giá trị đã lưu khi Lưu', () => {
    const cmp = create({
      mode: 'edit',
      tab: 'bao-hanh',
      editData: { id: 9, importDate: '2026-03-12', warehouseId: 55 } as MaintenanceRecord,
    });

    expect(cmp.form.controls.importDate.disabled).toBeTrue();
    expect(cmp.form.getRawValue().importDate).toEqual(new Date(2026, 2, 12));
  });

  it('tab Bảo dưỡng không đổi: Ngày nhập vẫn nhập được', () => {
    expect(create({ mode: 'add', tab: 'bao-duong' }).form.controls.importDate.enabled).toBeTrue();
  });

  it('lỗi 4: ô Thời hạn bảo hành chặn gõ "-" và "+", chữ số vẫn gõ được', () => {
    const cmp = create({ mode: 'add', tab: 'bao-hanh' });
    const minus = new KeyboardEvent('keydown', { key: '-', cancelable: true });
    const plus = new KeyboardEvent('keydown', { key: '+', cancelable: true });
    const digit = new KeyboardEvent('keydown', { key: '6', cancelable: true });

    cmp.handleMonthsKeydown(minus);
    cmp.handleMonthsKeydown(plus);
    cmp.handleMonthsKeydown(digit);

    expect(minus.defaultPrevented).toBeTrue();
    expect(plus.defaultPrevented).toBeTrue();
    expect(digit.defaultPrevented).toBeFalse();
  });

  it('tab Bảo dưỡng KHÔNG đổi: Tên hàng vẫn bắt buộc, chưa chọn hợp đồng thì 2 ô mở cho chọn tay', () => {
    const cmp = create({ mode: 'add', tab: 'bao-duong' });

    expect(cmp.form.controls.goodsCategoryId.enabled).toBeTrue();
    expect(cmp.form.controls.goodsId.enabled).toBeTrue();
    expect(cmp.form.controls.goodsId.errors).toEqual({ required: true });

    cmp.form.controls.serviceFromDate.setValue(new Date(2026, 9, 21));
    cmp.form.controls.serviceToDate.setValue(new Date(2026, 9, 20));
    expect(cmp.serviceRangeReversed()).toBeFalse();
  });

  describe('Thời hạn BH + Ngày bắt đầu BH tự điền theo tồn kho (anh Hà 23/10)', () => {
    it('tab Bảo hành: 2 ô KHÓA ngay từ đầu (đặc tả: Tự điền, khóa)', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });

      expect(cmp.form.controls.warrantyMonths.disabled).toBeTrue();
      expect(cmp.form.controls.warrantyStartDate.disabled).toBeTrue();
    });

    it('chọn hợp đồng + Lô → tra tồn kho theo Lô + Tên hàng, điền Thời hạn, Ngày bắt đầu, Ngày hết hạn', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      service.warrantyStock.and.returnValue(
        of({ warrantyStartDate: '2026-01-15', warrantyEndDate: '2028-01-15', warrantyMonths: 24 }),
      );
      cmp.form.controls.contractNo.setValue(tent.contractNo);

      pickLocation(cmp, 55);

      expect(service.warrantyStock).toHaveBeenCalledWith(55, 26, null);
      expect(cmp.form.getRawValue().warrantyMonths).toBe(24);
      expect(cmp.form.getRawValue().warrantyStartDate).toEqual(new Date(2026, 0, 15));
      expect(cmp.form.getRawValue().warrantyEndDate).toEqual(new Date(2028, 0, 15));
      expect(cmp.stockWarrantyMissing()).toBeFalse();
    });

    it('bug 26/10: chọn Số hợp đồng là tra theo Tên hàng ngay, chưa cần chọn vị trí', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      service.warrantyStock.and.returnValue(
        of({ warrantyStartDate: '2026-01-01', warrantyEndDate: '2028-01-01', warrantyMonths: 24 }),
      );

      cmp.form.controls.contractNo.setValue(tent.contractNo);

      expect(service.warrantyStock).toHaveBeenCalledWith(null, 26, null);
      expect(cmp.form.getRawValue().warrantyMonths).toBe(24);
      expect(cmp.form.getRawValue().warrantyStartDate).toEqual(new Date(2026, 0, 1));
    });

    it('tồn kho chưa có ngày bảo hành → 2 ô trống và hiện dòng nhắc', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      cmp.form.controls.contractNo.setValue(tent.contractNo);

      pickLocation(cmp, 55);

      expect(cmp.form.getRawValue().warrantyMonths).toBeNull();
      expect(cmp.form.getRawValue().warrantyStartDate).toBeNull();
      expect(cmp.stockWarrantyMissing()).toBeTrue();
    });

    it('tab Bảo dưỡng không tra tồn kho, 2 ô vẫn nhập được', () => {
      const cmp = create({ mode: 'add', tab: 'bao-duong' });

      pickLocation(cmp, 55);

      expect(service.warrantyStock).not.toHaveBeenCalled();
    });
  });

  describe('Ô cây "Đơn vị/vị trí lưu kho" (bao-hanh-vt-tb.md, anh Tú 23/10)', () => {
    it('chọn Lô → điền đủ 4 cấp, Thủ kho theo Nhà kho, nhãn ô là đường dẫn đầy đủ', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });

      pickLocation(cmp, 55);

      const raw = cmp.form.getRawValue();
      expect([raw.siteId, raw.buildingId, raw.compartmentId, raw.lotId]).toEqual([52, 53, 54, 55]);
      expect(service.warehouseKeeper).toHaveBeenCalledWith(53);
      expect(cmp.locationPath()).toBe('Điểm kho Phúc Lý / Nhà kho A2 / Ngăn 113 / Lô 01');
      expect(cmp.form.dirty).toBeTrue();
    });

    it('chọn Nhà kho → Ngăn, Lô trống; Lưu báo thiếu Ngăn, Lô dưới ô cây và không gọi API', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      fillRequiredExceptContract(cmp);
      cmp.form.controls.contractNo.setValue(tent.contractNo);

      pickLocation(cmp, 53);
      cmp.handleSubmit();

      const raw = cmp.form.getRawValue();
      expect([raw.siteId, raw.buildingId, raw.compartmentId, raw.lotId]).toEqual([52, 53, null, null]);
      expect(cmp.locationMissing()).toEqual(['qualityMaintenance.field.compartment', 'qualityMaintenance.field.lot']);
      expect(service.save).not.toHaveBeenCalled();
    });

    it('bug 26/10: Lô LUÔN bắt buộc — dừng ở Ngăn (kể cả Ngăn chưa chia lô) thì báo thiếu Lô, chọn Lô thì lưu được', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      fillRequiredExceptContract(cmp);
      cmp.form.controls.contractNo.setValue(tent.contractNo);

      pickLocation(cmp, 54);
      cmp.handleSubmit();
      expect(cmp.locationMissing()).toEqual(['qualityMaintenance.field.lot']);

      pickLocation(cmp, 56);
      cmp.handleSubmit();
      expect(cmp.locationMissing()).toEqual(['qualityMaintenance.field.lot']);
      expect(service.save).not.toHaveBeenCalled();

      pickLocation(cmp, 55);
      expect(cmp.locationMissing()).toEqual([]);
      cmp.handleSubmit();
      expect(service.save.calls.mostRecent().args[0].warehouseId).toBe(55);
    });

    it('tab Bảo dưỡng giữ luật cũ: Ngăn chưa chia lô thì Lô không bắt buộc', () => {
      const cmp = create({ mode: 'add', tab: 'bao-duong' });

      pickLocation(cmp, 56);

      expect(cmp.form.controls.lotId.errors).toBeNull();
    });

    it('Bỏ chọn → 4 cấp trống, Thủ kho xóa', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });
      pickLocation(cmp, 55);

      cmp.handleLocationClear();

      const raw = cmp.form.getRawValue();
      expect([raw.siteId, raw.buildingId, raw.compartmentId, raw.lotId]).toEqual([null, null, null, null]);
      expect(cmp.locationNode()).toBeNull();
      expect(cmp.keeper()).toBeNull();
    });

    it('Chi cục chỉ để bung, không chọn được', () => {
      const cmp = create({ mode: 'add', tab: 'bao-hanh' });

      expect(findLocationNode(cmp.locationNodes(), 51)?.selectable).toBeFalse();
      expect(findLocationNode(cmp.locationNodes(), 52)?.selectable).toBeTrue();
    });

    it('mở hồ sơ đã lưu ở Lô → ô cây hiện lại Lô đó, mở sẵn đường tới nút', () => {
      const cmp = create({
        mode: 'view',
        tab: 'bao-hanh',
        editData: { id: 9, siteId: 52, buildingId: 53, warehouseId: 55 } as MaintenanceRecord,
      });

      expect(cmp.locationNode()?.data?.id).toBe(55);
      expect(cmp.locationPath()).toBe('Điểm kho Phúc Lý / Nhà kho A2 / Ngăn 113 / Lô 01');
      expect(findLocationNode(cmp.locationNodes(), 54)?.expanded).toBeTrue();
    });
  });

  // ───── Kiểu quản lý serial + Số lượng theo lô + Bộ phận thiết bị + validate popup (bao-hanh-vt-tb.md 28/10) ─────
  describe('Kiểu quản lý serial', () => {
    /** Ghi lại tham số của lần `translate.instant` có khóa `key` gần nhất (mock mặc định chỉ trả lại khóa). */
    function messageParams(key: string): Record<string, unknown> | undefined {
      const spy = TestBed.inject(TranslateService).instant as unknown as jasmine.Spy;
      return spy.calls.all().filter((call) => call.args[0] === key).pop()?.args[1];
    }

    beforeEach(() => {
      // Mock mặc định là hàm trơn — bọc spy để đọc được tham số truyền vào câu báo.
    });

    function createWarranty(extra: Partial<MaintenanceFormDialogData> = {}, facade: Record<string, unknown> = {}) {
      const cmp = create({ mode: 'add', tab: 'bao-hanh', ...extra }, facade);
      spyOn(TestBed.inject(TranslateService), 'instant').and.callFake((key: string) => key);
      return cmp;
    }

    it('Thêm mới: ô Kiểu quản lý serial bắt buộc (mặc định trống), lấy danh mục SERIAL_TYPE — rỗng thì dự phòng nhúng 3 giá trị', () => {
      const cmp = createWarranty();

      expect(cmp.form.controls.serialType.value).toBeNull();
      expect(cmp.form.controls.serialType.errors).toEqual({ required: true });
      expect(cmp.form.controls.serialNo.errors).toEqual({ required: true });
      expect(cmp.serialTypeOptions().map((option) => option.value)).toEqual(['1', '2', '3']);
    });

    it('nhãn + placeholder ô serial đổi theo kiểu: chưa chọn → "Số serial"; 1 → "Số serial lô"; 2, 3 → "Số serial tổng"', () => {
      const cmp = createWarranty();
      expect(cmp.serialNoLabel()).toBe('qualityMaintenance.field.serialNo');
      expect(cmp.serialNoPlaceholder()).toBe('qualityMaintenance.placeholder.serialNo');

      cmp.form.controls.serialType.setValue('1');
      expect(cmp.serialNoLabel()).toBe('qualityMaintenance.field.serialNoLot');
      expect(cmp.serialNoPlaceholder()).toBe('qualityMaintenance.placeholder.serialNoLot');

      for (const type of ['2', '3']) {
        cmp.form.controls.serialType.setValue(type);
        expect(cmp.serialNoLabel()).toBe('qualityMaintenance.field.serialNoTotal');
        expect(cmp.serialNoPlaceholder()).toBe('qualityMaintenance.placeholder.serialNoTotal');
      }
    });

    it('chưa chọn kiểu → ẩn Số lượng theo lô và khung Bộ phận; kiểu 1 → chỉ Số lượng theo lô; kiểu 2 → không có gì thêm; kiểu 3 → chỉ khung Bộ phận', () => {
      const cmp = createWarranty();
      expect([cmp.showLotQty(), cmp.showParts()]).toEqual([false, false]);

      cmp.form.controls.serialType.setValue('1');
      expect([cmp.showLotQty(), cmp.showParts()]).toEqual([true, false]);

      cmp.form.controls.serialType.setValue('2');
      expect([cmp.showLotQty(), cmp.showParts()]).toEqual([false, false]);

      cmp.form.controls.serialType.setValue('3');
      expect([cmp.showLotQty(), cmp.showParts()]).toEqual([false, true]);
    });

    it('đổi từ kiểu 1 sang kiểu khác thì xóa Số lượng theo lô đã gõ', () => {
      const cmp = createWarranty();
      cmp.form.controls.serialType.setValue('1');
      cmp.form.controls.lotQty.setValue(50);

      cmp.form.controls.serialType.setValue('2');

      expect(cmp.form.controls.lotQty.value).toBeNull();
    });

    it('tab Bảo dưỡng không có Kiểu quản lý serial: không bắt buộc, không hiện 2 ô phụ, nhãn vẫn là "Số serial"', () => {
      const cmp = create({ mode: 'add', tab: 'bao-duong' });

      expect(cmp.form.controls.serialType.errors).toBeNull();
      expect(cmp.form.controls.serialNo.errors).toBeNull();
      cmp.form.controls.serialType.setValue('3');
      expect([cmp.showLotQty(), cmp.showParts()]).toEqual([false, false]);
      expect(cmp.serialNoLabel()).toBe('qualityMaintenance.field.serialNo');
    });

    it('mở hồ sơ kiểu 3 đã lưu: hiện Kiểu, Số serial tổng và đủ các dòng bộ phận theo thứ tự đã lưu', () => {
      const cmp = createWarranty({
        mode: 'view',
        editData: {
          id: 9,
          serialType: '3',
          serialNo: 'MPD-001',
          parts: [
            { id: 1, rowNo: 1, partName: 'Động cơ', partSerialNo: 'DC-01' },
            { id: 2, rowNo: 2, partName: null, partSerialNo: 'ML-02' },
          ],
        } as MaintenanceRecord,
      });

      expect(cmp.form.getRawValue().serialType).toBe('3');
      expect(cmp.showParts()).toBeTrue();
      expect(cmp.parts().map((row) => [row.partName, row.partSerialNo])).toEqual([
        ['Động cơ', 'DC-01'],
        ['', 'ML-02'],
      ]);
      expect(cmp.form.controls.serialType.disabled).toBeTrue();
    });

    it('mở hồ sơ kiểu 1: có Số lượng theo lô đã lưu, không có dòng bộ phận', () => {
      const cmp = createWarranty({ mode: 'view', editData: { id: 9, serialType: '1', lotQty: 120, parts: [] } as MaintenanceRecord });

      expect(cmp.showLotQty()).toBeTrue();
      expect(cmp.form.getRawValue().lotQty).toBe(120);
      expect(cmp.parts()).toEqual([]);
    });

    it('bảng Bộ phận: "+" thêm dòng trống, sửa ô, xóa dòng theo khóa; sửa là đánh dấu form đã đổi', () => {
      const cmp = createWarranty();
      cmp.form.controls.serialType.setValue('3');

      cmp.addPart();
      cmp.addPart();
      const [first, second] = cmp.parts();
      cmp.updatePart(first, { partName: 'Động cơ', partSerialNo: 'DC-01' });
      cmp.removePart(second);

      expect(cmp.parts().map((row) => [row.partName, row.partSerialNo])).toEqual([['Động cơ', 'DC-01']]);
      expect(cmp.form.dirty).toBeTrue();
    });

    describe('validate khi Lưu — popup Thông báo theo thứ tự md', () => {
      it('thiếu nhiều ô: MỘT popup "Vui lòng nhập/chọn các trường bắt buộc" liệt kê đúng thứ tự Số HĐ → Kiểu serial → Số serial → Loại BH → Đơn vị → Địa chỉ → Mô tả lỗi → Kết quả xử lý', () => {
        const cmp = createWarranty();
        pickLocation(cmp, 55);

        cmp.handleSubmit();

        expect(noticeMessage()).toBe('qualityMaintenance.message.requiredFields');
        expect(messageParams('qualityMaintenance.message.requiredFields')).toEqual({
          fields: [
            'qualityMaintenance.field.contractNo',
            'qualityMaintenance.field.serialType',
            'qualityMaintenance.field.serialNo',
            'qualityMaintenance.field.warrantyType',
            'qualityMaintenance.field.providerOrg',
            'qualityMaintenance.field.providerAddress',
            'qualityMaintenance.field.defectDesc',
            'qualityMaintenance.field.resultDesc',
          ].join(', '),
        });
        expect(service.save).not.toHaveBeenCalled();
      });

      it('nhãn Số serial trong danh sách thiếu theo kiểu đang chọn: kiểu 1 → "Số serial lô", kiểu 2/3 → "Số serial tổng"', () => {
        const cmp = createWarranty();
        pickLocation(cmp, 55);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('1');

        cmp.handleSubmit();
        expect(messageParams('qualityMaintenance.message.requiredFields')?.['fields']).toContain(
          'qualityMaintenance.field.serialNoLot',
        );

        cmp.form.controls.serialType.setValue('3');
        cmp.handleSubmit();
        expect(messageParams('qualityMaintenance.message.requiredFields')?.['fields']).toContain(
          'qualityMaintenance.field.serialNoTotal',
        );
      });

      it('Số serial toàn khoảng trắng vẫn tính là thiếu', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialNo.setValue('    ');

        cmp.handleSubmit();

        expect(messageParams('qualityMaintenance.message.requiredFields')?.['fields']).toBe(
          'qualityMaintenance.field.serialNoTotal',
        );
      });

      it('vị trí kho chưa đủ 4 cấp: kiểm TRƯỚC — lỗi dưới ô cây, KHÔNG mở popup Thông báo (dù còn thiếu ô khác)', () => {
        const cmp = createWarranty();
        pickLocation(cmp, 53);

        cmp.handleSubmit();

        expect(cmp.locationMissing()).toEqual(['qualityMaintenance.field.compartment', 'qualityMaintenance.field.lot']);
        expect(dialog.openDialog).not.toHaveBeenCalled();
        expect(service.save).not.toHaveBeenCalled();
      });

      it('kiểu 1: Số lượng theo lô = 0 / âm / thập phân → popup "phải là số nguyên lớn hơn 0", không lưu; để trống thì lưu được', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('1');

        for (const bad of [0, -5, 1.5]) {
          dialog.openDialog.calls.reset();
          cmp.form.controls.lotQty.setValue(bad);
          cmp.handleSubmit();
          expect(noticeMessage()).withContext(`${bad}`).toBe('qualityMaintenance.message.lotQtyInvalid');
        }
        expect(service.save).not.toHaveBeenCalled();

        cmp.form.controls.lotQty.setValue(null);
        cmp.handleSubmit();
        expect(service.save).toHaveBeenCalledTimes(1);
      });

      it('kiểu 3: dòng có nhập mà thiếu Số serial bộ phận → popup báo STT dòng (đếm cả dòng trống), không lưu', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('3');
        cmp.addPart();
        cmp.addPart();
        cmp.addPart();
        const [first, , third] = cmp.parts();
        cmp.updatePart(first, { partName: 'Động cơ', partSerialNo: 'DC-01' });
        cmp.updatePart(third, { partName: 'Bình dầu' });

        cmp.handleSubmit();

        expect(noticeMessage()).toBe('qualityMaintenance.message.partSerialRequired');
        expect(messageParams('qualityMaintenance.message.partSerialRequired')).toEqual({ row: 3 });
        expect(service.save).not.toHaveBeenCalled();
      });

      it('kiểu 3: serial bộ phận trùng (không phân biệt hoa thường) → popup liệt kê serial trùng, không lưu', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('3');
        cmp.addPart();
        cmp.addPart();
        const [first, second] = cmp.parts();
        cmp.updatePart(first, { partSerialNo: 'ab-01' });
        cmp.updatePart(second, { partSerialNo: 'AB-01' });

        cmp.handleSubmit();

        expect(noticeMessage()).toBe('qualityMaintenance.message.partSerialDuplicate');
        expect(messageParams('qualityMaintenance.message.partSerialDuplicate')).toEqual({ serials: 'ab-01' });
        expect(service.save).not.toHaveBeenCalled();
      });
    });

    describe('payload khi Lưu', () => {
      it('kiểu 3: gửi Kiểu + Số serial tổng + danh sách bộ phận đã cắt khoảng trắng, dòng trống bị bỏ, không có Số lượng theo lô', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('3');
        cmp.form.controls.serialNo.setValue(' MPD-001 ');
        cmp.addPart();
        cmp.addPart();
        cmp.addPart();
        const [first, , third] = cmp.parts();
        cmp.updatePart(first, { partName: ' Động cơ ', partSerialNo: ' DC-01 ' });
        cmp.updatePart(third, { partSerialNo: 'ML-02' });

        cmp.handleSubmit();

        const payload = service.save.calls.mostRecent().args[0];
        expect(payload.serialType).toBe('3');
        expect(payload.serialNo).toBe('MPD-001');
        expect(payload.lotQty).toBeNull();
        expect(payload.parts).toEqual([
          { partName: 'Động cơ', partSerialNo: 'DC-01' },
          { partName: null, partSerialNo: 'ML-02' },
        ]);
      });

      it('kiểu 1: gửi Số lượng theo lô (số), không gửi bộ phận — kể cả khi trước đó đã gõ bộ phận ở kiểu 3', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        cmp.form.controls.serialType.setValue('3');
        cmp.addPart();
        cmp.updatePart(cmp.parts()[0], { partName: 'Động cơ', partSerialNo: 'DC-01' });
        cmp.form.controls.serialType.setValue('1');
        cmp.form.controls.lotQty.setValue(250);

        cmp.handleSubmit();

        const payload = service.save.calls.mostRecent().args[0];
        expect(payload.serialType).toBe('1');
        expect(payload.lotQty).toBe(250);
        expect(payload.parts).toEqual([]);
      });

      it('kiểu 2: chỉ Số serial tổng — Số lượng theo lô null, bộ phận rỗng', () => {
        const cmp = createWarranty();
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);

        cmp.handleSubmit();

        const payload = service.save.calls.mostRecent().args[0];
        expect([payload.serialType, payload.serialNo, payload.lotQty, payload.parts]).toEqual([
          '2',
          'SN-TONG-01',
          null,
          [],
        ]);
      });
    });

    describe('Lưu và gửi duyệt — hỏi hình thức + ký số TRƯỚC khi lưu', () => {
      const internal: WarrantySubmitChoice = { request: { signSubmitMode: 'INTERNAL' } };

      it('chọn xong thì mới lưu rồi báo trang cha kèm lựa chọn để gửi duyệt', () => {
        const ask = jasmine.createSpy('askWarrantySubmitChoice').and.returnValue(of(internal));
        const cmp = createWarranty({}, { askWarrantySubmitChoice: ask });
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        const saved = jasmine.createSpy('saved');
        cmp.saved.subscribe(saved);

        cmp.handleSubmit(true);

        expect(ask).toHaveBeenCalledTimes(1);
        expect(service.save).toHaveBeenCalledTimes(1);
        expect(saved).toHaveBeenCalledOnceWith(
          jasmine.objectContaining({ submitAfterSave: true, submitChoice: internal }),
        );
      });

      it('Hủy ở popup Hình thức gửi duyệt / ký số → KHÔNG lưu gì, form giữ nguyên để sửa tiếp', () => {
        const ask = jasmine.createSpy('askWarrantySubmitChoice').and.returnValue(of(null));
        const cmp = createWarranty({}, { askWarrantySubmitChoice: ask });
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);
        const saved = jasmine.createSpy('saved');
        cmp.saved.subscribe(saved);

        cmp.handleSubmit(true);

        expect(service.save).not.toHaveBeenCalled();
        expect(saved).not.toHaveBeenCalled();
        expect(cmp.submitting()).toBeFalse();
      });

      it('form chưa hợp lệ thì chưa hỏi hình thức gửi duyệt (validate chạy trước popup)', () => {
        const ask = jasmine.createSpy('askWarrantySubmitChoice').and.returnValue(of(internal));
        const cmp = createWarranty({}, { askWarrantySubmitChoice: ask });
        pickLocation(cmp, 55);

        cmp.handleSubmit(true);

        expect(ask).not.toHaveBeenCalled();
        expect(noticeMessage()).toBe('qualityMaintenance.message.requiredFields');
      });

      it('"Lưu" thường không hỏi hình thức gửi duyệt', () => {
        const ask = jasmine.createSpy('askWarrantySubmitChoice');
        const cmp = createWarranty({}, { askWarrantySubmitChoice: ask });
        fillRequiredExceptContract(cmp);
        cmp.form.controls.contractNo.setValue(tent.contractNo);

        cmp.handleSubmit();

        expect(ask).not.toHaveBeenCalled();
        expect(service.save).toHaveBeenCalledTimes(1);
      });
    });
  });
});
