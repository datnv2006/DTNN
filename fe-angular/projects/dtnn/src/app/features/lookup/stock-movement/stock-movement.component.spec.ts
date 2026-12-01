import { FormBuilder } from '@angular/forms';
import { TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import vi from '../../../../../public/translate/vi.json';
import en from '../../../../../public/translate/en.json';
import { CommonDialogService } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { of, Subject, throwError } from 'rxjs';
import { QualityOptionService } from '../../quality/shared/services/quality-option.service';
import { StockMovementComponent } from './stock-movement.component';
import type { StockMovement, StockMovementDocument } from './stock-movement.dto';
import { StockMovementService } from './stock-movement.service';
import { DocumentPrintPreviewDialogComponent } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';

describe('StockMovementComponent', () => {
  let component: StockMovementComponent;
  let translate: TranslateService;
  let service: jasmine.SpyObj<StockMovementService>;
  let options: jasmine.SpyObj<QualityOptionService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  const row: StockMovement = { id: 1, warehouseId: 5, goodsId: 2, goodsCategoryName: 'Lương thực',
    goodsCode: 'GAO', goodsName: 'Gạo', siteName: 'Điểm kho A', buildingName: 'Kho A', compartmentName: 'Ngăn 1', lotName: null,
    quantity: 580, uom: 'kg', movementType: 'IMPORT', movementDate: '2026-10-12', voucherId: 40, voucherNo: 'PNK/01' };
  const doc: StockMovementDocument = { id: 40, docTypeCode: 'PNK', docTypeName: 'Phiếu nhập kho', docNo: 'PNK/01', docDate: '2026-10-12', creator: 'tester' };
  const result = { content: [row], totalElements: 25, totalPages: 3, pageSize: 10 };
  beforeEach(() => {
    service = jasmine.createSpyObj('StockMovementService', ['search', 'documents', 'preview', 'export', 'exportDocuments']);
    service.search.and.returnValue(of(result)); service.documents.and.returnValue(of([doc]));
    options = jasmine.createSpyObj('QualityOptionService', ['warehouseTree', 'goodsCategories', 'goodsOptions']);
    options.warehouseTree.and.returnValue(of([{ id: 5, code: 'KHO-A', name: 'Nhà kho A', whLevel: 'BUILDING', parentId: null, children: [] }])); options.goodsCategories.and.returnValue(of([])); options.goodsOptions.and.returnValue(of([]));
    dialog = jasmine.createSpyObj('CommonDialogService', ['openDialog']); dialog.openDialog.and.returnValue(of(null));
    TestBed.configureTestingModule({ imports: [StockMovementComponent, TranslateModule.forRoot()], providers: [FormBuilder, provideNoopAnimations(), provideCdtnnTheme('dtnn_v1'),
      { provide: StockMovementService, useValue: service }, { provide: QualityOptionService, useValue: options },
      { provide: CommonDialogService, useValue: dialog }] });
    translate = TestBed.inject(TranslateService);
    translate.setTranslation('vi', vi);
    translate.setTranslation('en', en);
    translate.use('vi');
    component = TestBed.runInInjectionContext(() => new StockMovementComponent());
  });
  it('spans the empty movement row across every column and keeps STT narrow as data changes', () => {
    service.search.and.returnValue(of({ ...result, content: [], totalElements: 0 }));
    const fixture = TestBed.createComponent(StockMovementComponent);
    fixture.nativeElement.style.width = '1200px';
    fixture.detectChanges();
    const table = (fixture.nativeElement as HTMLElement).querySelector('cdtnn-table')!;
    const orderHeader = table.querySelector('th')!;
    expect(table.querySelectorAll('th')).toHaveSize(11);
    expect(table.querySelector('tbody td')?.getAttribute('colspan')).toBe('11');
    expect(orderHeader.getBoundingClientRect().width).toBeLessThan(100);

    fixture.componentInstance.rows.set([row]);
    fixture.detectChanges();
    expect(table.querySelectorAll('.movement-row td')).toHaveSize(11);
    expect(table.querySelector('.movement-row td')?.textContent).toBe('1');
    expect(orderHeader.getBoundingClientRect().width).toBeLessThan(100);

    fixture.componentInstance.rows.set([]);
    fixture.detectChanges();
    expect(table.querySelector('tbody td')?.getAttribute('colspan')).toBe('11');
    expect(orderHeader.getBoundingClientRect().width).toBeLessThan(100);
    fixture.destroy();
  });
  it('spans an empty document row across all six headers and aligns loaded documents', () => {
    service.documents.and.returnValue(of([]));
    const fixture = TestBed.createComponent(StockMovementComponent);
    fixture.detectChanges();
    fixture.componentInstance.selectRow(row);
    fixture.detectChanges();
    const table = (fixture.nativeElement as HTMLElement).querySelector('.documents cdtnn-table')!;
    expect(table.querySelectorAll('th')).toHaveSize(6);
    expect(table.querySelector('tbody td')?.getAttribute('colspan')).toBe('6');
    fixture.componentInstance.docs.set([doc]);
    fixture.detectChanges();
    expect(table.querySelectorAll('tbody td')).toHaveSize(6);
    expect(table.querySelector('tbody td')?.textContent).toBe('1');
    fixture.destroy();
  });
  it('loads initial data with advanced filters hidden and only closes them after a valid advanced search', () => {
    component.ngOnInit(); expect(component.advancedOpen()).toBeFalse(); expect(component.rows()).toEqual([row]);
    component.advancedOpen.set(true);
    component.filterForm.patchValue({ fromDate: new Date(2026, 9, 13), toDate: new Date(2026, 9, 12) });
    component.search(true); expect(service.search).toHaveBeenCalledTimes(1); expect(translate.instant(component.error())).toContain('Từ ngày');
    expect(component.advancedOpen()).toBeTrue();
    component.filterForm.patchValue({ fromDate: new Date(2026, 9, 12) }); component.search(true);
    expect(component.advancedOpen()).toBeFalse();
    expect(service.search.calls.mostRecent().args[0].toDate).toBe('2026-10-12');
  });
  it('updates filters, direction options, table headers and documents when switching languages', () => {
    const fixture = TestBed.createComponent(StockMovementComponent);
    fixture.componentInstance.advancedOpen.set(true);
    fixture.detectChanges();
    fixture.componentInstance.selectRow(row);
    fixture.detectChanges();
    translate.use('en');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('h1')?.textContent).toBe(en.stockMovement.title);
    expect(element.querySelector('.field.location label')?.textContent).toBe(en.stockMovement.location);
    expect(element.querySelector('.quick-search input')?.getAttribute('placeholder')).toBe(en.stockMovement.quickSearch);
    expect(element.querySelector('.movement-row .pill')?.textContent).toBe(en.stockMovement.import);
    expect(element.querySelector('cdtnn-table th:nth-child(2)')?.textContent).toContain(en.stockMovement.category);
    expect(fixture.componentInstance.directions().map(option => option.label)).toEqual(['Receipt', 'Issue']);
    expect(element.querySelector('.selected-voucher')?.textContent).toContain('Goods receipt: PNK/01');
    expect(element.querySelector('.documents td cmm-button')?.textContent).toContain(en.stockMovement.viewDocument);
    expect(element.querySelector('.custom-cdtnn-paginator__summary')?.textContent).toContain('Total records');
    expect(element.querySelector('button[aria-label="Next page"]')).not.toBeNull();
    (element.querySelector('button[aria-label="Next page"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(service.search.calls.mostRecent().args[1]).toBe(1);
    expect(element.querySelector('.movement-row td')?.textContent).toBe('11');
    expect(element.textContent).toContain(row.goodsName!);
    translate.use('vi');
    fixture.detectChanges();
    expect(fixture.componentInstance.directions().map(option => option.label)).toEqual(['Nhập', 'Xuất']);
    fixture.destroy();
  });
  it('translates an existing validation error and empty state when switching languages', () => {
    const fixture = TestBed.createComponent(StockMovementComponent);
    fixture.detectChanges();
    fixture.componentInstance.filterForm.patchValue({ fromDate: new Date(2026, 9, 13), toDate: new Date(2026, 9, 12) });
    fixture.componentInstance.search();
    fixture.componentInstance.rows.set([]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(vi.stockMovement.invalidDateRange);
    translate.use('en');
    fixture.detectChanges();
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(en.stockMovement.invalidDateRange);
    expect(element.textContent).toContain(en.stockMovement.dataNotLoaded);
    expect(element.querySelector('.guide')?.textContent).toBe(en.stockMovement.documentsGuide);
    fixture.destroy();
  });
  it('ignores stale document responses when selection changes', () => {
    const first = new Subject<StockMovementDocument[]>(), second = new Subject<StockMovementDocument[]>();
    service.documents.and.returnValues(first, second);
    component.selectRow(row); component.selectRow({ ...row, id: 2 });
    first.next([doc]); expect(component.docs()).toEqual([]); expect(component.docsLoading()).toBeTrue();
    second.next([{ ...doc, id: 60, docNo: 'PXK/01' }]); second.complete();
    expect(component.docs()[0].id).toBe(60); expect(component.selected()?.id).toBe(2); expect(component.docsLoading()).toBeFalse();
  });
  it('keeps selection and the applied filters when changing pages', () => {
    component.quickForm.patchValue({ keyword: ' Gạo ' }); component.search(); component.selectRow(row);
    const other = { ...row, id: 2 };
    service.search.and.returnValues(of({ ...result, content: [other] }), of({ ...result, content: [row], totalElements: 1 }));
    component.quickForm.patchValue({ keyword: 'edited' }); component.changePage(1);
    expect(service.search.calls.argsFor(1)).toEqual([jasmine.objectContaining({ keyword: 'Gạo' }), 1, 10]);
    expect(service.search.calls.mostRecent().args).toEqual([jasmine.objectContaining({ keyword: 'Gạo', movementId: 1 }), 0, 1]);
    expect(component.selected()).toEqual(row); expect(component.docs()).toEqual([doc]); expect(component.from()).toBe(11);
    expect(component.rows()).toEqual([other]);
  });
  it('keeps and refreshes the selected dossier when its row remains in the filtered result', () => {
    component.search(); component.selectRow(row);
    service.search.and.returnValue(of({ ...result, content: [{ ...row, quantity: 600 }] }));
    component.quickForm.patchValue({ keyword: 'Gạo' }); component.search();
    expect(component.selected()?.quantity).toBe(600); expect(component.docs()).toEqual([doc]);
    expect(service.documents).toHaveBeenCalledTimes(2);
  });
  it('applies the warehouse filter immediately when choosing or clearing a tree node', () => {
    component.selectLocation({ id: 5 });
    expect(service.search.calls.mostRecent().args[0].warehouseId).toBe(5);
    component.selectLocation(null);
    expect(service.search.calls.mostRecent().args[0].warehouseId).toBeNull();
  });
  it('keeps the core warehouse selection in sync when selecting, clearing and resetting', () => {
    component.ngOnInit(); component.selectLocation({ id: 5 });
    expect(component.warehouseSelection()?.key).toBe('5');
    component.selectLocation(null); expect(component.warehouseSelection()).toBeNull();
    component.selectLocation({ id: 5 }); component.reset();
    expect(component.warehouseSelection()).toBeNull();
  });
  it('applies core pagination and resets to the first page when the page size changes', () => {
    component.quickForm.patchValue({ keyword: 'Gạo' }); component.search();
    component.changePagination({ currentPage: 2, recordPerPage: 10 });
    expect(service.search.calls.mostRecent().args).toEqual([jasmine.objectContaining({ keyword: 'Gạo' }), 1, 10]);
    component.changePagination({ currentPage: 2, recordPerPage: 20 });
    expect(service.search.calls.mostRecent().args).toEqual([jasmine.objectContaining({ keyword: 'Gạo' }), 0, 20]);
    expect(component.page()).toBe(0);
  });
  it('clears the selected dossier only when the row no longer matches the complete filter', () => {
    component.search(); component.selectRow(row);
    service.search.and.returnValues(of({ ...result, content: [{ ...row, id: 2 }] }), of({ ...result, content: [], totalElements: 0 }));
    component.quickForm.patchValue({ keyword: 'Máy phát điện' }); component.search();
    expect(component.selected()).toBeNull(); expect(component.docs()).toEqual([]); expect(component.docsLoading()).toBeFalse();
    expect(component.rows()[0].id).toBe(2); expect(component.total()).toBe(25);
  });
  it('cancels a pending selection check and dossier request when another search starts', () => {
    const oldDocs = new Subject<StockMovementDocument[]>();
    service.documents.and.returnValue(oldDocs); component.search(); component.selectRow(row);
    const oldCheck = new Subject<typeof result>();
    service.search.and.returnValues(of({ ...result, content: [] }), oldCheck,
      of({ ...result, content: [] }), of({ ...result, content: [], totalElements: 0 }));
    component.search(); component.search();
    oldCheck.next(result); oldDocs.next([doc]);
    expect(component.selected()).toBeNull(); expect(component.docs()).toEqual([]); expect(component.rows()).toEqual([]);
  });
  it('cancels outdated search results and documents when searching again', () => {
    const old = new Subject<typeof result>(), next = new Subject<typeof result>();
    service.search.and.returnValues(old, next); component.search(); component.search();
    old.next(result); expect(component.rows()).toEqual([]);
    next.next({ ...result, content: [], totalElements: 0 }); next.complete();
    expect(component.total()).toBe(0); expect(component.loading()).toBeFalse();
  });
  it('reports failed document requests and allows retry on the same row', () => {
    service.documents.and.returnValue(throwError(() => ({ error: { message: 'Không có quyền' } })));
    component.selectRow(row); expect(component.docsError()).toBe('Không có quyền'); expect(component.docsLoading()).toBeFalse();
    service.documents.and.returnValue(of([doc])); component.selectRow(row); expect(component.docsError()).toBe(''); expect(component.docs()).toEqual([doc]);
  });
  it('resets the dependent goods filter and cancels outdated goods options', () => {
    const first = new Subject<{ label: string; value: number }[]>(), second = new Subject<{ label: string; value: number }[]>();
    options.goodsOptions.and.returnValues(first, second); component.filterForm.patchValue({ goodsId: 99 });
    component.loadGoods(1); component.loadGoods(2); first.next([{ label: 'Gạo', value: 1 }]);
    expect(component.goods()).toEqual([]); second.next([{ label: 'Bơm', value: 2 }]);
    expect(component.goods()[0].value).toBe(2); expect(component.filterForm.controls.goodsId.value).toBeNull();
    options.goodsOptions.and.returnValue(of([])); component.reset(); expect(component.page()).toBe(0); expect(component.filterForm.controls.warehouseId.value).toBeNull();
  });
  it('opens the selected document in a read-only popup on this screen', () => {
    const blob = of(new Blob(['pdf'], { type: 'application/pdf' })); service.preview.and.returnValue(blob);
    component.preview(doc); expect(service.preview).toHaveBeenCalledWith(40);
    expect(dialog.openDialog).toHaveBeenCalledWith(DocumentPrintPreviewDialogComponent,
      { source$: blob, canDecide: false, banner: 'Phiếu nhập kho · PNK/01' }, { width: '1100px' });
  });
  it('renders two read-only lists and selects a movement with the keyboard', () => {
    const fixture = TestBed.createComponent(StockMovementComponent); fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('h1')?.textContent).toContain('Tra cứu lịch sử biến động hàng');
    expect(root.querySelector('.filters')).toBeNull();
    fixture.componentInstance.advancedOpen.set(true); fixture.detectChanges();
    expect(root.querySelectorAll('.fields .field')).toHaveSize(6);
    expect(root.textContent).toContain('Chọn một phiếu biến động');
    const movement = root.querySelector('.movement-row')!;
    movement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })); fixture.detectChanges();
    expect(root.querySelector('.movement-row.selected')).toBeTruthy(); expect(root.querySelectorAll('table')).toHaveSize(2);
    expect(root.querySelector('.documents')?.textContent).toContain('PNK/01');
    expect(root.querySelector('.documents')?.textContent).toContain('12/10/2026');
    fixture.componentInstance.reset(); fixture.detectChanges();
    expect(root.querySelector('.movement-row.selected')).toBeTruthy(); expect(root.querySelector('.documents')?.textContent).toContain('PNK/01');
    fixture.destroy();
  });
});
