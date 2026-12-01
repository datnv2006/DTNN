import { Location } from '@angular/common';
import { Component, EventEmitter, forwardRef, Input, Output } from '@angular/core';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import {
  type DynamicDocumentSavedEvent,
  DynamicDocumentWorkspaceComponent,
} from '@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component';
import type { DocHeaderDto } from '@features/document-dynamic/dto/document-dynamic.dto';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { TranslateModule } from '@ngx-translate/core';
import { MessageService } from 'primeng/api';
import { of, throwError } from 'rxjs';
import { DocumentManagementFacade } from '../../document-management.facade';
import { DocumentManagementService } from '../../services/document-management.service';
import { DocumentManagementStore } from '../../store/document-management.store';
import { FakeDocumentManagementService } from '../../testing/fake-document-management.service';
import { fakeProcessOptionProvider } from '../../testing/fake-process-option.service';
import { DocumentManagementDetailComponent } from './document-management-detail.component';

/** Thay form động thật (nặng, cần cả hệ thống cấu hình) bằng bản giả có cùng selector + input để kiểm ngữ cảnh host cấp. */
@Component({
  selector: 'app-dynamic-document-workspace',
  standalone: true,
  template: '',
  // `viewChild(DynamicDocumentWorkspaceComponent)` của host tìm theo lớp thật: bản giả phải khai cùng token
  providers: [{ provide: DynamicDocumentWorkspaceComponent, useExisting: forwardRef(() => StubWorkspaceComponent) }],
})
class StubWorkspaceComponent {
  @Input() embedded = false;
  @Input() directionInput: string | null = null;
  @Input() docCodeInput: string | null = null;
  @Input() menuCodeInput: string | null = null;
  @Input() goodsInput: string | null = null;
  @Input() methodInput: string | null = null;
  @Input() modeInput: string | null = null;
  @Input() idInput: string | number = '';
  @Input() returnUrlInput: string | null = null;
  @Input() saveGuard: (() => string | null) | null = null;
  @Output() readonly saved = new EventEmitter<DynamicDocumentSavedEvent>();
  dirty = false;

  hasUnsavedChanges(): boolean {
    return this.dirty;
  }
}

describe('DocumentManagementDetailComponent (3 ô cố định + form động)', () => {
  let router: Router;
  let location: Location;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let dynamic: jasmine.SpyObj<DocumentDynamicService>;

  async function create(mode: 'add' | 'edit' | 'view', id?: string): Promise<ComponentFixture<DocumentManagementDetailComponent>> {
    await TestBed.configureTestingModule({
      imports: [DocumentManagementDetailComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        DocumentManagementStore,
        DocumentManagementFacade,
        { provide: DocumentManagementService, useClass: FakeDocumentManagementService },
        fakeProcessOptionProvider,
        MessageService,
        provideRouter([]),
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: DocumentDynamicService, useValue: dynamic },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              data: { mode },
              paramMap: convertToParamMap(id ? { id } : {}),
              queryParamMap: convertToParamMap({}),
            },
            data: of({ mode }),
            paramMap: of(convertToParamMap(id ? { id } : {})),
            queryParamMap: of(convertToParamMap({})),
          },
        },
      ],
    })
      .overrideComponent(DocumentManagementDetailComponent, {
        remove: { imports: [DynamicDocumentWorkspaceComponent] },
        add: { imports: [StubWorkspaceComponent] },
      })
      .compileComponents();
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    location = TestBed.inject(Location);
    spyOn(location, 'replaceState');
    const fixture = TestBed.createComponent(DocumentManagementDetailComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  const asDto = (value: object): DocHeaderDto => value as unknown as DocHeaderDto;

  const stub = (fixture: ComponentFixture<unknown>): StubWorkspaceComponent | null =>
    fixture.debugElement.query(By.directive(StubWorkspaceComponent))?.componentInstance ?? null;

  beforeEach(() => {
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['confirmDiscardChanges']);
    dynamic = jasmine.createSpyObj<DocumentDynamicService>('DocumentDynamicService', ['getMinutesById']);
  });

  describe('Thêm mới', () => {
    let fixture: ComponentFixture<DocumentManagementDetailComponent>;

    beforeEach(async () => {
      fixture = await create('add');
    });

    it('mặc định Nhập hàng: gen ngay form QDNH với menu nhập, chưa chọn loại hàng / hình thức', () => {
      const workspace = stub(fixture);
      expect(workspace).not.toBeNull();
      expect(workspace?.embedded).toBeTrue();
      expect(workspace?.docCodeInput).toBe('QDNH');
      expect(workspace?.menuCodeInput).toBe('NHAP_HANG_QT');
      expect(workspace?.directionInput).toBe('import');
      expect(workspace?.goodsInput).toBeNull();
      expect(workspace?.methodInput).toBeNull();
      expect(workspace?.returnUrlInput).toBe('/document-management');
      expect(fixture.componentInstance.nx()).toBe('nhap');
      expect(fixture.componentInstance.locked()).toBeFalse();
    });

    it('Loại hàng lấy từ nhóm hàng của menu (mã nhóm), Hình thức theo loại hàng đã chọn — Vật tư chỉ có 2 hình thức nhập', () => {
      const cmp = fixture.componentInstance;
      expect(cmp.loaiHangOptions().map((o) => o.value)).toEqual(['LT', 'MUOI', 'VT']);

      cmp.onLoaiHangChange('VT');
      expect(cmp.hinhThucOptions().map((o) => o.value)).toEqual(['NHAP_DTHAU', 'NHAP_KHAC']);
      cmp.onLoaiHangChange('LT');
      expect(cmp.hinhThucOptions()).toHaveSize(5);
    });

    it('chọn loại hàng + hình thức đẩy xuống form động qua input', () => {
      const cmp = fixture.componentInstance;
      cmp.onLoaiHangChange('LT');
      cmp.onHinhThucChange('NHAP_DTHAU');
      fixture.detectChanges();

      expect(stub(fixture)?.goodsInput).toBe('LT');
      expect(stub(fixture)?.methodInput).toBe('NHAP_DTHAU');
    });

    it('đổi loại hàng làm hình thức không còn hợp lệ thì bỏ chọn hình thức', () => {
      const cmp = fixture.componentInstance;
      cmp.onLoaiHangChange('LT');
      cmp.onHinhThucChange('NHAP_DCNB');
      expect(cmp.hinhThuc()).toBe('NHAP_DCNB');

      cmp.onLoaiHangChange('VT-CHCN');
      expect(cmp.hinhThuc()).toBeNull();

      cmp.onHinhThucChange('NHAP_KHAC');
      cmp.onLoaiHangChange('MUOI');
      expect(cmp.hinhThuc()).toBe('NHAP_KHAC');
    });

    it('đổi sang Xuất hàng dựng lại form với QDXH + menu xuất và bỏ hình thức của chiều nhập', () => {
      const cmp = fixture.componentInstance;
      const before = stub(fixture);
      cmp.onLoaiHangChange('LT');
      cmp.onHinhThucChange('NHAP_DTHAU');

      cmp.onNhapXuatChange('xuat');
      fixture.detectChanges();

      const after = stub(fixture);
      expect(after).not.toBe(before);
      expect(after?.docCodeInput).toBe('QDXH');
      expect(after?.menuCodeInput).toBe('XUAT_HANG_QT');
      expect(after?.directionInput).toBe('export');
      expect(cmp.hinhThuc()).toBeNull();
      expect(cmp.hinhThucOptions().map((o) => o.value)).toContain('XUAT_XBAN');
    });

    it('form đã nhập dở thì hỏi trước khi đổi Nhập/Xuất; giữ lại thì khôi phục ô và không dựng lại form', () => {
      const cmp = fixture.componentInstance;
      const before = stub(fixture) as StubWorkspaceComponent;
      before.dirty = true;

      cmp.onNhapXuatChange('xuat');
      expect(feedback.confirmDiscardChanges).toHaveBeenCalledTimes(1);
      expect(cmp.formNx()).toBe('nhap');

      const [, onCancel] = feedback.confirmDiscardChanges.calls.mostRecent().args;
      onCancel?.();
      fixture.detectChanges();
      expect(cmp.nx()).toBe('nhap');
      expect(stub(fixture)).toBe(before);
    });

    it('xác nhận bỏ dữ liệu thì mới đổi sang form xuất', () => {
      const cmp = fixture.componentInstance;
      (stub(fixture) as StubWorkspaceComponent).dirty = true;

      cmp.onNhapXuatChange('xuat');
      const [onDiscard] = feedback.confirmDiscardChanges.calls.mostRecent().args;
      onDiscard();
      fixture.detectChanges();

      expect(cmp.formNx()).toBe('xuat');
      expect(stub(fixture)?.docCodeInput).toBe('QDXH');
    });

    it('saveGuard chỉ cho lưu khi đã chọn cả Loại hàng lẫn Hình thức', () => {
      const cmp = fixture.componentInstance;
      expect(cmp.saveGuard()).not.toBeNull();
      cmp.onLoaiHangChange('LT');
      expect(cmp.saveGuard()).not.toBeNull();
      cmp.onHinhThucChange('NHAP_DTHAU');
      expect(cmp.saveGuard()).toBeNull();
      expect(stub(fixture)?.saveGuard).toBe(cmp.saveGuard);
    });

    it('lưu xong: khoá 3 ô, chuyển sang Xem, đổi URL host sang bản ghi mới và không dựng lại form', () => {
      const cmp = fixture.componentInstance;
      const workspace = stub(fixture) as StubWorkspaceComponent;

      workspace.saved.emit({ docHeaderId: 55, viewMode: true });
      fixture.detectChanges();

      expect(cmp.locked()).toBeTrue();
      expect(cmp.mode()).toBe('view');
      expect(location.replaceState).toHaveBeenCalledWith('/document-management/55');
      expect(stub(fixture)).toBe(workspace);

      cmp.onNhapXuatChange('xuat');
      cmp.onLoaiHangChange('MUOI');
      expect(cmp.nx()).toBe('nhap');
      expect(cmp.loaiHang()).toBeNull();
    });

    it('lưu và ở lại chế độ Sửa thì URL host là /edit', () => {
      (stub(fixture) as StubWorkspaceComponent).saved.emit({ docHeaderId: 56, viewMode: false });
      expect(location.replaceState).toHaveBeenCalledWith('/document-management/56/edit');
      expect(fixture.componentInstance.mode()).toBe('edit');
    });

    it('quay lại danh sách: hỏi xác nhận khi form đang nhập dở', () => {
      const cmp = fixture.componentInstance;
      cmp.goBack();
      expect(router.navigate).toHaveBeenCalledWith(['/document-management']);

      (router.navigate as jasmine.Spy).calls.reset();
      (stub(fixture) as StubWorkspaceComponent).dirty = true;
      cmp.goBack();
      expect(router.navigate).not.toHaveBeenCalled();
      feedback.confirmDiscardChanges.calls.mostRecent().args[0]();
      expect(router.navigate).toHaveBeenCalledWith(['/document-management']);
    });
  });

  describe('Sửa / Xem bản ghi có sẵn', () => {
    const record = {
      docHeaderId: 12,
      direction: 'EXPORT',
      docTypeCode: 'QDXH',
      method: 'XUAT_XBAN',
      attrs: { GOODS_CATEGORY_CODE: 'MUOI' },
    };

    it('Sửa: lấy loại chứng từ + 3 giá trị từ bản ghi, khoá cả 3 ô, mở form theo id', async () => {
      dynamic.getMinutesById.and.returnValue(of(asDto(record)));
      const fixture = await create('edit', '12');
      const cmp = fixture.componentInstance;

      expect(dynamic.getMinutesById).toHaveBeenCalledWith(12);
      expect(cmp.nx()).toBe('xuat');
      expect(cmp.loaiHang()).toBe('MUOI');
      expect(cmp.hinhThuc()).toBe('XUAT_XBAN');
      expect(cmp.locked()).toBeTrue();
      const workspace = stub(fixture);
      expect(workspace?.docCodeInput).toBe('QDXH');
      expect(workspace?.menuCodeInput).toBe('XUAT_HANG_QT');
      expect(workspace?.idInput).toBe(12);
      expect(workspace?.modeInput).toBeNull();
    });

    it('Xem: form động mở ở chế độ Xem', async () => {
      dynamic.getMinutesById.and.returnValue(of(asDto({ ...record, direction: 'IMPORT', docTypeCode: 'QDNH', method: 'NHAP_DTHAU' })));
      const fixture = await create('view', '12');

      expect(stub(fixture)?.docCodeInput).toBe('QDNH');
      expect(stub(fixture)?.modeInput).toBe('view');
    });

    it('bản ghi cũ chưa có loại hàng thì để trống, vẫn mở được form', async () => {
      dynamic.getMinutesById.and.returnValue(of(asDto({ ...record, attrs: {} })));
      const fixture = await create('view', '12');

      expect(fixture.componentInstance.loaiHang()).toBeNull();
      expect(stub(fixture)).not.toBeNull();
    });

    it('chưa nạp xong bản ghi thì chưa dựng form (không đoán loại chứng từ)', async () => {
      dynamic.getMinutesById.and.returnValue(new (await import('rxjs')).Subject() as never);
      const fixture = await create('edit', '12');

      expect(stub(fixture)).toBeNull();
      expect(fixture.componentInstance.ready()).toBeFalse();
    });

    it('không đọc được bản ghi thì về danh sách', async () => {
      dynamic.getMinutesById.and.returnValue(throwError(() => new Error('404')));
      await create('view', '12');

      expect(router.navigate).toHaveBeenCalledWith(['/document-management']);
    });
  });
});
