import { DocumentListComponent } from './document-list.component';
import { DestroyRef, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

describe('DocumentListComponent: clone', () => {
  it('opens create with the source id and current menu context without writing a copy', () => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.router = { navigate: jasmine.createSpy() };
    list.basePath = () => ['/document-dynamic/menu', 'NHAP_HANG_QT'];
    list.contextQuery = () => ({ goods: 'LT', method: 'NHAP_DTHAU' });
    list.listActions = { run: jasmine.createSpy().and.returnValue(of(false)) };
    list.destroyRef = { onDestroy: () => () => {} };
    list.reloadIf = jasmine.createSpy();

    list.onRowAction('clone', { docHeaderId: 1234, docTypeCode: 'QDNH' });

    expect(list.router.navigate).toHaveBeenCalledWith(['/document-dynamic/menu', 'NHAP_HANG_QT', 'create'], {
      queryParams: { docCode: 'QDNH', cloneFrom: 1234, goods: 'LT', method: 'NHAP_DTHAU' },
    });
    expect(list.listActions.run).not.toHaveBeenCalled();
  });
});

describe('DocumentListComponent: configured columns', () => {
  it('does not bring hidden import report fields back into the list', () => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.activeDocType = () => ({ code: 'BCKQ', requireApproval: 1, listCols: [
      { fieldKey: 'DOC_NO', isDefault: 1, label: 'Số báo cáo' },
      { fieldKey: 'ORG_UNIT_NAME', isDefault: 0, label: 'Đơn vị báo cáo' },
      { fieldKey: 'DOC_DATE', isDefault: 0, label: 'Ngày báo cáo' },
    ] });
    list.direction = () => 'import';
    list.ctx = { selectedGoods: () => null };
    list.buildColumns();
    expect(list.columns[0].map((column: any) => column.field)).not.toContain('ORG_UNIT_NAME');
    expect(list.columns[0].map((column: any) => column.field)).not.toContain('DOC_DATE');
    expect(list.columns[0].map((column: any) => column.field)).toContain('DOC_NO');
  });
});

describe('DocumentListComponent: cột Ngày xử lý (quy-uoc-ql-nk.md)', () => {
  const listFor = (direction: string): any => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.activeDocType = () => ({ code: 'BCKQ', requireApproval: 1, listCols: [
      { fieldKey: 'DOC_NO', isDefault: 1, label: 'Số báo cáo', sortOrder: 1 },
      { fieldKey: 'PROCESSED_AT', isDefault: 1, label: 'Ngày xử lý', sortOrder: 2 },
      { fieldKey: 'ABSTRACT', isDefault: 1, label: 'Trích yếu', sortOrder: 3 },
      { fieldKey: 'APPROVAL_STATUS', isDefault: 1, label: 'Trạng thái', sortOrder: 4 },
    ] });
    list.direction = () => direction;
    list.ctx = { selectedGoods: () => null };
    list.buildColumns();
    return list;
  };

  it('nhập hàng: đứng ngay sau Trạng thái, trước Thao tác', () => {
    const columns = listFor('import').columns[0];
    expect(columns.map((column: any) => column.field)).toEqual(['DOC_NO', 'ABSTRACT', 'approvalStatus', 'PROCESSED_AT', '']);
    expect(columns[3].header).toBe('Ngày xử lý');
    expect(columns.map((column: any) => column.index)).toEqual([1, 2, 3, 4, 5]);
  });

  it('xuất hàng (loại chứng từ dùng chung): không hiện', () => {
    expect(listFor('export').columns[0].map((column: any) => column.field)).toEqual(['DOC_NO', 'ABSTRACT', 'approvalStatus', '']);
  });

  it('giá trị đọc từ attrs PROCESSED_AT, hiện dạng ngày', () => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.activeDocType = () => ({ code: 'PNK' });
    expect(list.listCellDisplay({ attrs: { PROCESSED_AT: '2026-10-29' } }, 'PROCESSED_AT')).toBe('29/10/2026');
    expect(list.listCellDisplay({ attrs: {} }, 'PROCESSED_AT')).toBe('—');
  });
});

describe('DocumentListComponent: nạp lại khi nơi khác vừa lưu chứng từ', () => {
  const listOf = (active: string | null): any => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.activeDocCode = () => active;
    list.loadDocuments = jasmine.createSpy();
    return list;
  };

  it('cùng loại đang xem ⇒ nạp lại', () => {
    const list = listOf('PKTCL');
    list.reloadOnSaved('PKTCL');
    expect(list.loadDocuments).toHaveBeenCalledTimes(1);
  });

  it('loại khác đang xem ⇒ không nạp lại', () => {
    const list = listOf('PKTCL');
    list.reloadOnSaved('BBLM');
    expect(list.loadDocuments).not.toHaveBeenCalled();
  });

  it('không biết loại (xóa) hoặc danh sách chưa chọn loại ⇒ nạp lại', () => {
    const byDelete = listOf('PKTCL');
    byDelete.reloadOnSaved(null);
    const noActive = listOf(null);
    noActive.reloadOnSaved('BBLM');
    expect(byDelete.loadDocuments).toHaveBeenCalledTimes(1);
    expect(noActive.loadDocuments).toHaveBeenCalledTimes(1);
  });
});

describe('DocumentListComponent: Nhân bản theo chiều', () => {
  const listOf = (direction: 'import' | 'export'): any => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.direction = () => direction;
    list.activeDocType = () => ({ code: 'LXK', requireApproval: 1 });
    return list;
  };
  const actions = (list: any) =>
    list.rowActionsOf({ approvalStatus: 'DaDuyet', canSign: false }).menuItems.map((i: any) => i.action);

  it('danh sách xuất hàng bỏ Nhân bản ở menu ⋮', () => {
    expect(actions(listOf('export'))).not.toContain('clone');
    expect(actions(listOf('export'))).toContain('download');
  });

  it('danh sách nhập hàng giữ Nhân bản', () => {
    expect(actions(listOf('import'))).toContain('clone');
  });
});

describe('DocumentListComponent: cột ô chọn hiện tên (checklist xuất hàng 1.2)', () => {
  const list: any = Object.create(DocumentListComponent.prototype);
  list.activeDocType = () => null;

  it('ưu tiên tên BE tra sẵn (attrLabels), thiếu thì hiện giá trị gốc như cũ', () => {
    const row = { attrs: { WAREHOUSE_ID: '5', STOREHOUSE_ID: '51' }, attrLabels: { WAREHOUSE_ID: 'Điểm kho Hà Đông' } };

    expect(list.listCellDisplay(row, 'WAREHOUSE_ID')).toBe('Điểm kho Hà Đông');
    expect(list.listCellDisplay(row, 'STOREHOUSE_ID')).toBe('51');
    expect(list.listCellDisplay({ attrs: { WAREHOUSE_ID: '5' } }, 'WAREHOUSE_ID')).toBe('5');
  });

  it('cột số đại lượng ⇒ dấu chấm ngăn nghìn; năm và mã/ID giữ nguyên', () => {
    const l: any = Object.create(DocumentListComponent.prototype);
    l.activeDocType = () => ({
      fields: [
        { fieldKey: 'TOTAL_QTY', widget: 'LABEL', dataType: 'NUMBER' },
        { fieldKey: 'PLAN_YEAR', widget: 'NUMBER', dataType: 'NUMBER' },
        { fieldKey: 'ORG_UNIT_ID', widget: 'LABEL', dataType: 'NUMBER' },
      ],
    });
    const row = { attrs: { TOTAL_QTY: '1500000', PLAN_YEAR: '2026', ORG_UNIT_ID: '1234' } };

    expect(l.listCellDisplay(row, 'TOTAL_QTY')).toBe('1.500.000');
    expect(l.listCellDisplay(row, 'PLAN_YEAR')).toBe('2026');
    expect(l.listCellDisplay(row, 'ORG_UNIT_ID')).toBe('1234');
  });

  it('chỉ danh sách xuất hàng xin tên; danh sách nhập giữ cách hiện cũ', () => {
    const paramsOf = (direction: 'import' | 'export', tab = 'ALL', tabsShown = false) => {
      const l: any = Object.create(DocumentListComponent.prototype);
      l.statusTab = () => tab;
      l.statusTabsShown = () => tabsShown;
      l.direction = () => direction;
      l.quickForm = { controls: { keyword: { value: '' } } };
      l.filterForm = { value: {} };
      l.fieldFilterDefinitions = () => [];
      l.fieldFilterValues = () => ({});
      l.activeDocCode = () => 'LXK';
      l.activeStep = () => null;
      l.ctx = { selectedMethod: () => null, selectedProc: () => null };
      l.page = () => 0;
      l.pageSize = () => 10;
      l.sortField = () => null;
      l.sortDirection = () => null;
      return l.buildSearchParams();
    };

    expect(paramsOf('export').withLabels).toBeTrue();
    expect(paramsOf('import').withLabels).toBeUndefined();
  });

  it('tab trạng thái: chọn Dự thảo thì lọc theo trạng thái đó, Tất cả hoặc tab ẩn thì không lọc', () => {
    const paramsOf = (tab: string, tabsShown: boolean) => {
      const l: any = Object.create(DocumentListComponent.prototype);
      l.statusTab = () => tab;
      l.statusTabsShown = () => tabsShown;
      l.direction = () => 'export';
      l.quickForm = { controls: { keyword: { value: '' } } };
      l.filterForm = { value: {} };
      l.fieldFilterDefinitions = () => [];
      l.fieldFilterValues = () => ({});
      l.activeDocCode = () => 'PXK';
      l.activeStep = () => null;
      l.ctx = { selectedMethod: () => null, selectedProc: () => null };
      l.page = () => 0;
      l.pageSize = () => 10;
      return l.buildSearchParams();
    };

    expect(paramsOf('DuThao', true).approvalStatus).toBe('DuThao');
    expect(paramsOf('ALL', true).approvalStatus).toBeUndefined();
    expect(paramsOf('DuThao', false).approvalStatus).toBeUndefined();
  });
});

describe('DocumentListComponent: ô danh sách Quyết định xuất hàng', () => {
  const listOf = (direction: 'import' | 'export', docGroup = 'DECISION'): any => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.direction = () => direction;
    list.activeDocType = () => ({ code: 'QDXH', docGroup });
    return list;
  };
  const longAbstract = 'V/v giao nhiệm vụ xuất gạo hỗ trợ học sinh năm học 2026 - 2027';

  it('Trích yếu bị cắt 30 ký tự + giữ chữ đủ cho tooltip', () => {
    const view = listOf('export').listCellView({ attrs: { ABSTRACT: longAbstract } }, 'ABSTRACT');

    expect(view.text).toBe('V/v giao nhiệm vụ xuất gạo hỗ…');
    expect(view.truncated).toBeTrue();
    expect(view.full).toBe(longAbstract);
  });

  it('chiều nhập và các cột khác không bị cắt', () => {
    expect(listOf('import').listCellView({ attrs: { ABSTRACT: longAbstract } }, 'ABSTRACT').truncated).toBeFalse();
    expect(listOf('export').listCellView({ attrs: { DECISION_NO: longAbstract } }, 'DECISION_NO').truncated).toBeFalse();
  });
});

describe('DocumentListComponent: chọn nhiều dòng để xóa', () => {
  const listOf = (direction: 'import' | 'export', code: string): any => {
    const list: any = Object.create(DocumentListComponent.prototype);
    list.selectedRows = signal([]);
    list.direction = () => direction;
    list.activeDocType = () => ({ code });
    list.listActions = { deleteMany: jasmine.createSpy('deleteMany').and.returnValue(of(true)) };
    list.destroyRef = { onDestroy: () => () => {} };
    list.loadDocuments = jasmine.createSpy('loadDocuments');
    return list;
  };

  it('chỉ giữ dòng Dự thảo khi tích chọn', () => {
    const list = listOf('export', 'BKCH_X');
    list.handleSelectionChange([
      { docHeaderId: 1, approvalStatus: 'DuThao' },
      { docHeaderId: 2, approvalStatus: 'DaDuyet' },
      { docHeaderId: 3, approvalStatus: 'TuChoi' },
    ]);

    expect(list.selectedRows().map((r: any) => r.docHeaderId)).toEqual([1]);
    list.handleClearSelection();
    expect(list.selectedRows()).toEqual([]);
  });

  it('nút Xóa: gọi xóa các dòng đã tích rồi nạp lại danh sách; hành động khác bị bỏ qua', () => {
    const list = listOf('export', 'LXK');
    list.selectedRows.set([{ docHeaderId: 1 }, { docHeaderId: 2 }]);

    list.handleBulkAction('khac');
    expect(list.listActions.deleteMany).not.toHaveBeenCalled();

    list.handleBulkAction('delete');
    expect(list.listActions.deleteMany).toHaveBeenCalledWith([{ docHeaderId: 1 }, { docHeaderId: 2 }]);
    expect(list.loadDocuments).toHaveBeenCalled();
    expect(list.selectedRows()).toEqual([]);
  });
});
