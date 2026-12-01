import { TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateModule } from '@ngx-translate/core';
import { DialogService } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { DocFieldKeyService } from '../../../../doc-field-key/services/doc-field-key.service';
import { WIDGET_OPTIONS } from '../../../../doc-type/constants/doc-type.const';
import { DocTypeConfigDraftStore } from '../../../store/doc-type-config-draft.store';
import { DocTypeTabFieldsComponent } from './doc-type-tab-fields.component';

/**
 * Ô "Điều khiển" của tab Trường trên form: danh sách nạp từ AP_DOMAIN TYPE=FIELD_WIDGET để thêm kiểu ô mới không phải
 * sửa code; hằng WIDGET_OPTIONS chỉ là mặc định khi danh mục chưa được seed.
 */
describe('DocTypeTabFieldsComponent — danh sách Điều khiển', () => {
  let component: DocTypeTabFieldsComponent;

  const setup = async (widgets: { value: string; label: string }[]): Promise<void> => {
    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [DocTypeTabFieldsComponent, NoopAnimationsModule, TranslateModule.forRoot()],
        providers: [
          DocTypeConfigDraftStore,
          { provide: DialogService, useValue: jasmine.createSpyObj<DialogService>('DialogService', ['open']) },
          {
            provide: CrudFeedbackService,
            useValue: jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['confirm']),
          },
          {
            provide: DocFieldKeyService,
            useValue: jasmine.createSpyObj<DocFieldKeyService>('DocFieldKeyService', { listActive: of([]) }),
          },
        ],
      })
      .compileComponents();

    TestBed.inject(DocTypeConfigDraftStore).init(
      'edit',
      { docTypeId: 7, code: 'PNK', name: 'Phiếu nhập kho', status: 1 },
      [],
      [],
      [],
      widgets,
    );

    const fixture = TestBed.createComponent(DocTypeTabFieldsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  };

  const values = (): string[] => component.widgetSelectOptions().map((option) => option.value);

  it('danh mục chưa được seed: dùng đúng các kiểu mặc định WIDGET_OPTIONS, giữ thứ tự', async () => {
    await setup([]);

    // So với chính hằng fallback — danh sách viết cứng 10 kiểu cũ lệch từ 06/10 (thêm RICHTEXT, PREVIEW, TREESELECT…).
    expect(values()).toEqual(WIDGET_OPTIONS.map((option) => option.value));
    expect(values().slice(0, 3)).toEqual(['INPUT', 'NUMBER', 'DATE']);
  });

  it('đã seed: lấy theo AP_DOMAIN — server trả A→Z vẫn được xếp lại theo thứ tự quen thuộc', async () => {
    await setup([
      { value: 'DATE', label: 'Chọn ngày' },
      { value: 'INPUT', label: 'Ô nhập' },
      { value: 'SELECT', label: 'Danh sách chọn' },
    ]);

    expect(values()).toEqual(['INPUT', 'DATE', 'SELECT']);
  });

  it('thêm kiểu mới ở AP_DOMAIN: có ngay trong ô chọn mà không sửa code, đứng sau các kiểu đã biết', async () => {
    await setup([
      { value: 'SIGNATURE', label: 'Chữ ký' },
      { value: 'INPUT', label: 'Ô nhập' },
      { value: 'COLOR', label: 'Chọn màu' },
    ]);

    expect(values()).toEqual(['INPUT', 'COLOR', 'SIGNATURE']);
    expect(component.widgetSelectOptions().find((option) => option.value === 'COLOR')?.label).toBe('Chọn màu');
  });

  it('chế độ Xem: hiện nhãn trong danh mục; kiểu không còn trong danh mục thì hiện nguyên mã, trống thì "—"', async () => {
    await setup([{ value: 'INPUT', label: 'Ô nhập' }]);

    expect(component.widgetLabel('INPUT')).toBe('Ô nhập');
    expect(component.widgetLabel('LEGACY_WIDGET')).toBe('LEGACY_WIDGET');
    expect(component.widgetLabel(null)).toBe('—');
  });

  it('ghi đè nguồn riêng rồi trả về từ điển không giữ tham chiếu và tham số của nguồn cũ', async () => {
    await setup([]);
    const store = TestBed.inject(DocTypeConfigDraftStore);
    store.init('edit', { code: 'TEST', name: 'Test', status: 1,
      fields: [{ fieldKey: 'QTY', widget: 'SELECT', params: [{ paramName: 'old', fixedValue: 'ACTIVE' }] }],
    }, [{ fieldKey: 'QTY', labelVi: 'Lượng', dataType: 'NUMBER', storage: 'ATTR',
      sourceKind: 'API', sourceRef: 'OLD_ENDPOINT' }], []);
    expect(component.effectiveSourceRef(store.getDraft().fields![0])).toBe('OLD_ENDPOINT');
    component.changeSource(0, 'SQL');
    expect(component.effectiveSourceKind(store.getDraft().fields![0])).toBe('SQL');
    expect(component.effectiveSourceRef(store.getDraft().fields![0])).toBe('');
    expect(store.getDraft().fields![0].params).toEqual([]);
    component.update(0, { sourceRef: 'SELECT 1 FROM DUAL' });
    expect(component.effectiveSourceRef(store.getDraft().fields![0])).toBe('SELECT 1 FROM DUAL');
    component.changeSource(0, null);
    expect(component.effectiveSourceRef(store.getDraft().fields![0])).toBe('OLD_ENDPOINT');
  });
});
