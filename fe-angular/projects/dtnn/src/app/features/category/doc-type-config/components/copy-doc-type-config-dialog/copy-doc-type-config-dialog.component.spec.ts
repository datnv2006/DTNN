import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import type { DocType } from '../../../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../../../doc-type/services/doc-type.service';
import { CopyDocTypeConfigDialogComponent } from './copy-doc-type-config-dialog.component';

/**
 * Popup Nhân bản cấu hình (cau-hinh-chung-tu.md §3.3): chỉ chép phần cấu hình sang một chứng từ ĐÃ CÓ.
 * Danh sách đích do backend lọc; popup chỉ lo chọn đích, chặn khi chưa chọn và không đóng khi backend từ chối.
 */
describe('CopyDocTypeConfigDialogComponent', () => {
  let fixture: ComponentFixture<CopyDocTypeConfigDialogComponent>;
  let component: CopyDocTypeConfigDialogComponent;
  let service: jasmine.SpyObj<DocTypeService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  const source: DocType = { docTypeId: 1, code: 'PNK', name: 'Phiếu nhập kho', status: 1 };
  const docType = (id: number, code: string, name: string): DocType => ({ docTypeId: id, code, name, status: 1 });

  const setup = async (targets: DocType[]): Promise<void> => {
    service = jasmine.createSpyObj<DocTypeService>('DocTypeService', ['getCopyTargets', 'copyConfig']);
    service.getCopyTargets.and.returnValue(of(targets));
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [CopyDocTypeConfigDialogComponent, NoopAnimationsModule, TranslateModule.forRoot()],
        providers: [
          { provide: DocTypeService, useValue: service },
          { provide: DynamicDialogRef, useValue: dialogRef },
          { provide: DynamicDialogConfig, useValue: { data: { source } } },
        ],
      })
      .compileComponents();

    fixture = TestBed.createComponent(CopyDocTypeConfigDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  };

  it('hỏi backend danh sách đích của chứng từ gốc và hiện dạng "Mã — Tên"', async () => {
    await setup([docType(2, 'PXK', 'Phiếu xuất kho'), docType(3, 'BKCH', 'Bảng kê cân hàng')]);

    expect(service.getCopyTargets).toHaveBeenCalledOnceWith('PNK');
    expect(component.targetOptions()).toEqual([
      { value: 'PXK', label: 'PXK — Phiếu xuất kho' },
      { value: 'BKCH', label: 'BKCH — Bảng kê cân hàng' },
    ]);
    expect(component.isEmpty()).toBe(false);
  });

  it('không còn chứng từ nào chưa cấu hình: ô chọn trống và hiện gợi ý tạo chứng từ ở Danh mục', async () => {
    await setup([]);

    expect(component.targetOptions()).toEqual([]);
    expect(component.isEmpty()).toBe(true);
    expect(fixture.nativeElement.querySelector('.copy-config-dialog__hint')).not.toBeNull();
  });

  it('bấm Nhân bản khi chưa chọn đích: báo lỗi, KHÔNG gọi API', async () => {
    await setup([docType(2, 'PXK', 'Phiếu xuất kho')]);

    component.handleSubmit();
    fixture.detectChanges();

    expect(service.copyConfig).not.toHaveBeenCalled();
    expect(component.showRequiredError()).toBe(true);
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('chọn đích rồi Nhân bản: gọi copyConfig(gốc, đích) và đóng popup bằng chứng từ đích', async () => {
    const copied = docType(2, 'PXK', 'Phiếu xuất kho');
    await setup([copied]);
    service.copyConfig.and.returnValue(of(copied));

    component.onTargetChange('PXK');
    component.handleSubmit();

    expect(service.copyConfig).toHaveBeenCalledOnceWith('PNK', 'PXK');
    expect(dialogRef.close).toHaveBeenCalledOnceWith(copied);
  });

  it('backend từ chối (đích vừa bị người khác cấu hình): giữ popup mở để chọn đích khác', async () => {
    await setup([docType(2, 'PXK', 'Phiếu xuất kho')]);
    service.copyConfig.and.returnValue(throwError(() => ({ status: 400 })));

    component.onTargetChange('PXK');
    component.handleSubmit();

    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(component.submitting()).toBe(false);
  });

  it('Hủy: đóng popup, không ghi gì', async () => {
    await setup([docType(2, 'PXK', 'Phiếu xuất kho')]);

    component.handleCancel();

    expect(service.copyConfig).not.toHaveBeenCalled();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(null);
  });
});
