import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import type { DocFieldKeyDto } from '../../../../doc-field-key/dto/doc-field-key.dto';
import { DocTypeService } from '../../../../doc-type/services/doc-type.service';
import { DocTypeConfigDraftStore } from '../../../store/doc-type-config-draft.store';
import { DocTypeTabTemplateComponent } from './doc-type-tab-template.component';

/**
 * Tab Mẫu in — "Quét placeholder" đọc tệp .docx THẬT qua backend (cau-hinh-chung-tu.md §4.8), và ô Khoá có cả
 * DOC_NO · DOC_DATE · SIGNER_NAME dù Từ điển trường chưa khai.
 */
describe('DocTypeTabTemplateComponent', () => {
  let fixture: ComponentFixture<DocTypeTabTemplateComponent>;
  let component: DocTypeTabTemplateComponent;
  let store: DocTypeConfigDraftStore;
  let service: jasmine.SpyObj<DocTypeService>;
  let toast: jasmine.SpyObj<ToastService>;

  const dictionary = [{ fieldKey: 'CONTRACT_NO', labelVi: 'Số hợp đồng', dataType: 'STRING', isLocked: 0 }] as DocFieldKeyDto[];

  const setup = async (templatePath: string | null): Promise<void> => {
    service = jasmine.createSpyObj<DocTypeService>('DocTypeService', ['scanTemplatePlaceholders']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'warn', 'info']);

    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [DocTypeTabTemplateComponent, NoopAnimationsModule, TranslateModule.forRoot()],
        providers: [
          DocTypeConfigDraftStore,
          { provide: DocTypeService, useValue: service },
          { provide: ToastService, useValue: toast },
        ],
      })
      .compileComponents();

    store = TestBed.inject(DocTypeConfigDraftStore);
    store.init(
      'edit',
      {
        docTypeId: 7,
        code: 'PNK',
        name: 'Phiếu nhập kho',
        status: 1,
        templatePath,
        fields: [{ fieldKey: 'CONTRACT_NO', widget: 'INPUT', params: [] }],
      },
      dictionary,
      [],
    );

    fixture = TestBed.createComponent(DocTypeTabTemplateComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  };

  it('chưa nhập đường dẫn tệp mẫu: báo lỗi, KHÔNG gọi backend', async () => {
    await setup(null);

    component.scan();

    expect(service.scanTemplatePlaceholders).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalled();
  });

  it('có đường dẫn: gửi đường dẫn lên backend rồi thêm dòng ánh xạ cho placeholder đọc được', async () => {
    await setup('minio://dtnn-template/pnk.docx');
    service.scanTemplatePlaceholders.and.returnValue(of(['${CONTRACT_NO}', '${DOC_NO}']));

    component.scan();

    expect(service.scanTemplatePlaceholders).toHaveBeenCalledOnceWith('minio://dtnn-template/pnk.docx');
    expect((store.getDraft().templateFields ?? []).map((row) => row.placeholder)).toEqual(['${CONTRACT_NO}', '${DOC_NO}']);
    expect(toast.success).toHaveBeenCalled();
    expect(component.scanning()).toBe(false);
  });

  it('không có placeholder mới: báo thông tin, không thêm dòng', async () => {
    await setup('minio://dtnn-template/pnk.docx');
    service.scanTemplatePlaceholders.and.returnValue(of([]));

    component.scan();

    expect(store.getDraft().templateFields).toEqual([]);
    expect(toast.info).toHaveBeenCalled();
  });

  it('backend không đọc được tệp: bảng ánh xạ giữ nguyên và nút Quét mở lại', async () => {
    await setup('minio://dtnn-template/hong.docx');
    service.scanTemplatePlaceholders.and.returnValue(throwError(() => ({ status: 400 })));

    component.scan();

    expect(store.getDraft().templateFields).toEqual([]);
    expect(component.scanning()).toBe(false);
  });

  it('ô Khoá có cả DOC_NO · DOC_DATE · SIGNER_NAME dù Từ điển trường chưa khai', async () => {
    await setup(null);

    const values = component.keyOptions().map((option) => option.value);

    expect(values).toEqual(['CONTRACT_NO', 'DOC_NO', 'DOC_DATE', 'SIGNER_NAME']);
  });
});
