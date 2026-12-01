import type { TemplateRef } from '@angular/core';
import type { DocType, DocTypeField } from '@features/category/doc-type/dto/doc-type.dto';
import {
  activeQualityListCols,
  labelLookupKey,
  labelParams,
  labeledListField,
  QUALITY_DOC_LIST_COLUMNS,
  type QualityDocColumnTemplates,
  qualityDocCellText,
  qualityDocColumns,
  qualityRowCellText,
  rawListValue,
} from './quality-doc-tabs.const';

const tpl = (name: string) => ({ name }) as unknown as TemplateRef<unknown>;
const templates = {
  docNo: tpl('docNo'),
  date: tpl('date'),
  status: tpl('status'),
  action: tpl('action'),
  cell: tpl('cell'),
};

const docType = (extra: Partial<DocType> = {}): DocType =>
  ({
    code: 'BBNTBQ',
    name: 'Biên bản nghiệm thu bảo quản',
    status: 1,
    fields: [
      { fieldKey: 'DOC_NO', label: 'Số biên bản', widget: 'LABEL' },
      { fieldKey: 'WAREHOUSE_ID', label: 'Điểm kho', widget: 'SELECT' },
      { fieldKey: 'STOREHOUSE_ID', label: 'Kho', widget: 'SELECT', dependsOn: 'WAREHOUSE_ID' },
      { fieldKey: 'GOODS_NAME', label: 'Tên hàng', widget: 'INPUT' },
    ],
    listCols: [
      { fieldKey: 'WAREHOUSE_ID', label: 'Điểm kho', sortOrder: 3 },
      { fieldKey: 'DOC_NO', label: 'Số biên bản', sortOrder: 1, widthPx: 200 },
      { fieldKey: 'APPROVAL_STATUS', label: 'Trạng thái duyệt', sortOrder: 9 },
      { fieldKey: 'GOODS_NAME', label: null, sortOrder: 2 },
      { fieldKey: 'STOREKEEPER_NAME', label: 'Thủ kho', sortOrder: 4, status: 0 },
    ],
    ...extra,
  }) as DocType;

describe('quality-doc-tabs cột theo cấu hình', () => {
  it('chưa khai cột (hoặc chưa nạp cấu hình) ⇒ 5 cột mặc định + Thao tác', () => {
    const cols = qualityDocColumns(docType({ listCols: [] }), templates)[0];
    expect(cols.map((c) => c.field)).toEqual(['docNo', 'contractNo', 'abstractText', 'createdAt', 'approvalStatus', '']);
    expect(qualityDocColumns(null, templates)[0]).toHaveSize(6);
  });

  it('có khai ⇒ theo thứ tự sortOrder, bỏ cột tắt + cột trạng thái, nhãn rơi về nhãn trường, đuôi Trạng thái + Thao tác', () => {
    const cols = qualityDocColumns(docType(), templates)[0];
    expect(cols.map((c) => c.field)).toEqual(['DOC_NO', 'GOODS_NAME', 'WAREHOUSE_ID', 'approvalStatus', '']);
    expect(cols.map((c) => c.header).slice(0, 3)).toEqual(['Số biên bản', 'Tên hàng', 'Điểm kho']);
    expect(cols[0].customTemplate).toBe(templates.docNo);
    expect(cols[1].customTemplate).toBe(templates.cell);
    expect(cols[0]['width']).toBe('200px');
    expect(cols.map((c) => c.index)).toEqual([1, 2, 3, 4, 5]);
    expect(activeQualityListCols(docType())).toHaveSize(3);
  });

  it('chỉ trường dạng chọn mới tra nhãn; tham số lấy theo ô cha của dòng', () => {
    expect(labeledListField(docType(), 'WAREHOUSE_ID')?.fieldKey).toBe('WAREHOUSE_ID');
    expect(labeledListField(docType(), 'GOODS_NAME')).toBeNull();
    expect(labeledListField(docType(), 'KHONG_CO')).toBeNull();
    const kho = labeledListField(docType(), 'STOREHOUSE_ID');
    expect(labelParams(kho!, { WAREHOUSE_ID: 9, STOREHOUSE_ID: '16' })).toEqual({ WAREHOUSE_ID: '9' });
    expect(labelParams(kho!, null)).toEqual({ WAREHOUSE_ID: '' });
    expect(labelLookupKey('STOREHOUSE_ID', { WAREHOUSE_ID: '9' })).toBe('STOREHOUSE_ID|{"WAREHOUSE_ID":"9"}');
  });

  it('Điểm kho/Kho tra tên theo ô cây chưa lưu ⇒ dùng chính ID của cấp đó làm tham số', () => {
    const site = { fieldKey: 'WAREHOUSE_ID', widget: 'LABEL', dependsOn: 'QUALITY_LOCATION_ID' } as DocTypeField;
    expect(labelParams(site, { WAREHOUSE_ID: '9', STOREHOUSE_ID: '16' })).toEqual({ QUALITY_LOCATION_ID: '9' });
    expect(labelParams(site, { QUALITY_LOCATION_ID: '41', WAREHOUSE_ID: '9' })).toEqual({ QUALITY_LOCATION_ID: '41' });
  });

  it('ô cha hiếm khi là đối tượng thì ghi JSON, không còn "[object Object]"; thiếu thì chuỗi rỗng', () => {
    const kho = labeledListField(docType(), 'STOREHOUSE_ID');
    expect(labelParams(kho!, { WAREHOUSE_ID: { id: 9 } })).toEqual({ WAREHOUSE_ID: '{"id":9}' });
    expect(labelParams(kho!, { WAREHOUSE_ID: undefined })).toEqual({ WAREHOUSE_ID: '' });
  });

  it('uses actual optional parent keys when resolving labels', () => {
    const kho = { ...labeledListField(docType(), 'STOREHOUSE_ID')!, dependsOn: 'WAREHOUSE_ID?' };
    expect(labelParams(kho, { WAREHOUSE_ID: 9 })).toEqual({ WAREHOUSE_ID: '9' });
    expect(labelParams(kho, null)).toEqual({ WAREHOUSE_ID: '' });
  });

  it('giá trị ô: attrs trước, rồi thuộc tính camelCase', () => {
    expect(rawListValue({ attrs: { WAREHOUSE_ID: '9' } }, 'WAREHOUSE_ID')).toBe('9');
    expect(rawListValue({ docNo: 'BB-1', attrs: {} } as object, 'DOC_NO')).toBe('BB-1');
  });

  it('chữ hiển thị: trống "—", mã → tên (cả danh sách mã), ngày ISO → dd/MM/yyyy', () => {
    const labels = new Map([
      ['9', 'Điểm kho Phúc Lý'],
      ['89', 'Ngăn 113'],
    ]);
    const fmt = (iso: string) => iso.slice(8, 10) + '/' + iso.slice(5, 7) + '/' + iso.slice(0, 4);
    expect(qualityDocCellText('', labels, fmt)).toBe('—');
    expect(qualityDocCellText(null, labels, fmt)).toBe('—');
    expect(qualityDocCellText('9', labels, fmt)).toBe('Điểm kho Phúc Lý');
    expect(qualityDocCellText('89,90', labels, fmt)).toBe('Ngăn 113, 90');
    expect(qualityDocCellText('2026-10-13', null, fmt)).toBe('13/10/2026');
    expect(qualityDocCellText('Thóc tẻ', null, fmt)).toBe('Thóc tẻ');
  });
});

const attrTemplates: QualityDocColumnTemplates = {
  docNo: tpl('docNo'),
  date: tpl('date'),
  status: tpl('status'),
  action: tpl('action'),
  attr: tpl('attr'),
};

describe('QUALITY_DOC_LIST_COLUMNS', () => {
  it('chưa cấu hình cột danh sách ⇒ bộ cột mặc định (6 cột)', () => {
    const cols = QUALITY_DOC_LIST_COLUMNS(attrTemplates, null)[0];
    expect(cols.map((c) => c.field)).toEqual(['docNo', 'contractNo', 'abstractText', 'createdAt', 'approvalStatus', '']);
  });

  it('listCols chỉ có dòng ngừng hiệu lực hoặc cột trạng thái ⇒ vẫn dùng bộ mặc định', () => {
    const cfg = {
      listCols: [
        { fieldKey: 'GOODS_NAME', status: 0 },
        { fieldKey: 'APPROVAL_STATUS', status: 1 },
      ],
    } as Pick<DocType, 'fields' | 'listCols'>;
    expect(QUALITY_DOC_LIST_COLUMNS(attrTemplates, cfg)[0]).toHaveSize(6);
  });

  it('có listCols ⇒ dựng theo cấu hình: xếp SORT_ORDER, bỏ STATUS=0 và cột trạng thái, thêm Trạng thái + Thao tác', () => {
    const cfg = {
      fields: [{ fieldKey: 'GOODS_NAME', label: 'Tên hàng hóa' }],
      listCols: [
        { fieldKey: 'GOODS_NAME', sortOrder: 3, label: null, widthPx: 200, status: 1 },
        { fieldKey: 'DOC_NO', sortOrder: 1, label: 'Số biên bản', status: 1 },
        { fieldKey: 'APPROVAL_STATUS', sortOrder: 2, label: 'Trạng thái duyệt', status: 1 },
        { fieldKey: 'ORDER_NO', sortOrder: 4, label: 'Số lệnh', status: 0 },
        { fieldKey: 'SAMPLING_ROUND', sortOrder: 2, label: 'Đợt lấy mẫu', status: 1 },
      ],
    } as unknown as Pick<DocType, 'fields' | 'listCols'>;

    const cols = QUALITY_DOC_LIST_COLUMNS(attrTemplates, cfg)[0];

    expect(cols.map((c) => c.field)).toEqual(['DOC_NO', 'SAMPLING_ROUND', 'GOODS_NAME', 'approvalStatus', '']);
    expect(cols.map((c) => c.index)).toEqual([1, 2, 3, 4, 5]);
    expect(cols[0].customTemplate).toBe(attrTemplates.docNo);
    expect(cols[1].customTemplate).toBe(attrTemplates.attr);
    expect(cols[2].header).toBe('Tên hàng hóa'); // LABEL trống ⇒ lấy nhãn của trường
    expect(cols[2]['width']).toBe('200px');
    expect(cols[3].customTemplate).toBe(attrTemplates.status);
    expect(cols[4].customTemplate).toBe(attrTemplates.action);
  });
});

describe('qualityRowCellText', () => {
  const fmt = (v: string) => `D(${v})`;

  it('ưu tiên giá trị ở attrs theo đúng khoá', () => {
    expect(qualityRowCellText({ attrs: { GOODS_NAME: 'Gạo' } }, 'GOODS_NAME', fmt)).toBe('Gạo');
  });

  it('không có ở attrs ⇒ lấy thuộc tính DOC_HEADER cùng tên (camelCase)', () => {
    const row = { attrs: {}, contractNo: 'HD-01' } as { attrs: Record<string, string> };
    expect(qualityRowCellText(row, 'CONTRACT_NO', fmt)).toBe('HD-01');
  });

  it('chuỗi dạng yyyy-MM-dd được định dạng ngày', () => {
    expect(qualityRowCellText({ attrs: { HANDOVER_TIME: '2026-10-13' } }, 'HANDOVER_TIME', fmt)).toBe('D(2026-10-13)');
  });

  it('không có giá trị ⇒ "—"', () => {
    expect(qualityRowCellText({ attrs: { A: '' } }, 'A', fmt)).toBe('—');
    expect(qualityRowCellText({}, 'B', fmt)).toBe('—');
  });

  it('cột lưu mã ⇒ đổi sang nhãn; mã lạ giữ nguyên; nhiều mã cách nhau bằng dấu phẩy đổi từng mã', () => {
    const labels = new Map([
      ['0', 'Trước khi nhập kho'],
      ['4', 'Trước khi xuất kho'],
    ]);
    expect(qualityRowCellText({ attrs: { INSPECTION_KIND: '0' } }, 'INSPECTION_KIND', fmt, { labels })).toBe('Trước khi nhập kho');
    expect(qualityRowCellText({ attrs: { INSPECTION_KIND: '9' } }, 'INSPECTION_KIND', fmt, { labels })).toBe('9');
    expect(qualityRowCellText({ attrs: { INSPECTION_KIND: '0, 4' } }, 'INSPECTION_KIND', fmt, { labels })).toBe(
      'Trước khi nhập kho, Trước khi xuất kho',
    );
  });

  it('cột số ⇒ phân cách nghìn bằng dấu chấm, thập phân bằng dấu phẩy', () => {
    expect(qualityRowCellText({ attrs: { DOC_QTY: '1234567.5' } }, 'DOC_QTY', fmt, { number: true })).toBe('1.234.567,5');
    expect(qualityRowCellText({ attrs: { DOC_QTY: 'abc' } }, 'DOC_QTY', fmt, { number: true })).toBe('abc');
  });

  it('cột số có bảng nhãn (ô tự điền nguồn SQL) ⇒ nhãn là số vẫn phân cách nghìn, nhãn chữ giữ nguyên', () => {
    const qty = new Map([['100000', '100000']]);
    expect(qualityRowCellText({ attrs: { DOC_QTY: '100000' } }, 'DOC_QTY', fmt, { number: true, labels: qty })).toBe('100.000');
    const names = new Map([['218', 'Ngăn A1']]);
    expect(qualityRowCellText({ attrs: { X: '218' } }, 'X', fmt, { number: true, labels: names })).toBe('Ngăn A1');
  });
});
