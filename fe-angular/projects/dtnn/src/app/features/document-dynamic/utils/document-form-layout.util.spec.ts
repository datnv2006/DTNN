import { isGroupedNumberKey, isPlainNumberText, isSourceSuggestCol, isYearFieldKey } from './document-form-layout.util';

describe('isSourceSuggestCol', () => {
  const supplier = { widget: 'INPUT', sourceKind: 'SQL', defaultExpr: 'SOURCE_VALUE()' };

  it('BBLM: cột INPUT / DATE có nguồn SQL, API hoặc SIGNER và khai SOURCE_VALUE() thì điền gợi ý', () => {
    expect(isSourceSuggestCol('BBLM', supplier)).toBeTrue();
    expect(isSourceSuggestCol('BBLM', { widget: 'date', sourceKind: 'sql', defaultExpr: ' source_value ( ) ' })).toBeTrue();
    expect(isSourceSuggestCol('BBLM', { ...supplier, sourceKind: 'API' })).toBeTrue();
    expect(isSourceSuggestCol(' bblm ', supplier)).toBeTrue();
  });

  it('BBLM_VT (vật tư): Chức vụ ở bảng thành phần điền gợi ý theo người được chọn, vẫn sửa được', () => {
    expect(isSourceSuggestCol('BBLM_VT', supplier)).toBeTrue();
    expect(isSourceSuggestCol(' bblm_vt ', supplier)).toBeTrue();
    expect(isSourceSuggestCol('BBLM_VT', { ...supplier, defaultExpr: null })).toBeFalse();
    expect(isSourceSuggestCol('BBLM_VT', { ...supplier, widget: 'SELECT' })).toBeFalse();
  });

  it('chứng từ khác BBLM / BBLM_VT giữ nguyên cách chạy cũ dù cột khai SOURCE_VALUE() (vd Tên hàng của lưới GOODS ở BBGN)', () => {
    expect(isSourceSuggestCol('BBGN', supplier)).toBeFalse();
    expect(isSourceSuggestCol('BBBGM_VT', supplier)).toBeFalse();
    expect(isSourceSuggestCol('PKTCL', supplier)).toBeFalse();
    expect(isSourceSuggestCol(null, supplier)).toBeFalse();
    expect(isSourceSuggestCol(undefined, supplier)).toBeFalse();
    expect(isSourceSuggestCol('', supplier)).toBeFalse();
  });

  it('BBLM nhưng cột không khai SOURCE_VALUE() thì không tự điền', () => {
    expect(isSourceSuggestCol('BBLM', { widget: 'INPUT', sourceKind: 'SQL', defaultExpr: null })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { widget: 'INPUT', sourceKind: 'SQL' })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { widget: 'INPUT', sourceKind: 'SQL', defaultExpr: "'03'" })).toBeFalse();
  });

  it('thiếu nguồn từ xa hoặc không phải ô nhập chữ / ngày thì không áp dụng', () => {
    expect(isSourceSuggestCol('BBLM', { ...supplier, sourceKind: 'STATIC' })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { ...supplier, sourceKind: null })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { ...supplier, widget: 'SELECT' })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { ...supplier, widget: 'NUMBER' })).toBeFalse();
    expect(isSourceSuggestCol('BBLM', { sourceKind: 'SQL', defaultExpr: 'SOURCE_VALUE()' })).toBeFalse();
  });
});

describe('isYearFieldKey', () => {
  it('nhận khoá năm: YEAR hoặc kết thúc _YEAR, không phân biệt hoa thường', () => {
    expect(isYearFieldKey('MFG_YEAR')).toBeTrue();
    expect(isYearFieldKey('PLAN_YEAR')).toBeTrue();
    expect(isYearFieldKey('YEAR')).toBeTrue();
    expect(isYearFieldKey(' inspection_year ')).toBeTrue();
  });

  it('không nhận khoá khác hoặc rỗng', () => {
    expect(isYearFieldKey('TOTAL_QTY')).toBeFalse();
    expect(isYearFieldKey('YEARLY_QTY')).toBeFalse();
    expect(isYearFieldKey('MFGYEAR')).toBeFalse();
    expect(isYearFieldKey('')).toBeFalse();
    expect(isYearFieldKey(null)).toBeFalse();
    expect(isYearFieldKey(undefined)).toBeFalse();
  });
});

import { sectionTitleFor } from './document-form-layout.util';

describe('sectionTitleFor — ẩn tiêu đề khối đầu không tên (checklist xuất hàng 1.9)', () => {
  it('QĐ / LXK / PXK / BBGN_X xuất hàng: khối "Thông tin chung" không có tiêu đề', () => {
    for (const code of ['QDXH', 'LXK', 'PXK', 'BBGN_X', ' lxk ']) {
      expect(sectionTitleFor(code, 'Thông tin chung')).withContext(code).toBe('');
    }
  });

  it('khối có tên khác và chứng từ khác giữ nguyên tiêu đề', () => {
    expect(sectionTitleFor('LXK', 'Bên giao')).toBe('Bên giao');
    expect(sectionTitleFor('QDXH', 'Căn cứ thực hiện')).toBe('Căn cứ thực hiện');
    expect(sectionTitleFor('PNK', 'Thông tin chung')).toBe('Thông tin chung');
    expect(sectionTitleFor(null, 'Thông tin chung')).toBe('Thông tin chung');
  });
});

import { gridEmptyMessageFor } from './document-form-layout.util';

describe('gridEmptyMessageFor — bảng hàng rỗng của Biên bản giao nhận xuất (checklist xuất hàng 6.1)', () => {
  it('BBGN_X: lưới GOODS rỗng hiện "Chưa khai báo hàng hóa."', () => {
    expect(gridEmptyMessageFor('BBGN_X', 'GOODS')).toBe('Chưa khai báo hàng hóa.');
    expect(gridEmptyMessageFor(' bbgn_x ', 'goods')).toBe('Chưa khai báo hàng hóa.');
  });

  it('chứng từ / lưới khác dùng câu chung (null)', () => {
    expect(gridEmptyMessageFor('BBGN_X', 'DELIVERER_REPS')).toBeNull();
    expect(gridEmptyMessageFor('LXK', 'GOODS')).toBeNull();
    expect(gridEmptyMessageFor(null, 'GOODS')).toBeNull();
  });
});

import { isUntitledSection } from './document-form-layout.util';

describe('isUntitledSection', () => {
  it('khối có mã bắt đầu NOTITLE_ (không phân biệt hoa thường) thì không vẽ tiêu đề', () => {
    expect(isUntitledSection('NOTITLE_CRITERIA_SUMMARY')).toBeTrue();
    expect(isUntitledSection(' notitle_x ')).toBeTrue();
  });

  it('khối thường — kể cả tên trùng mã như SEC1 — giữ tiêu đề', () => {
    expect(isUntitledSection('S03_CONCLUSION')).toBeFalse();
    expect(isUntitledSection('SEC1')).toBeFalse();
    expect(isUntitledSection(null)).toBeFalse();
  });
});

describe('isGroupedNumberKey', () => {
  it('đại lượng (khối lượng, tiền, số bao) ⇒ ngăn nghìn', () => {
    expect(isGroupedNumberKey('DOC_QTY')).toBeTrue();
    expect(isGroupedNumberKey('INSPECTED_QTY')).toBeTrue();
    expect(isGroupedNumberKey('TOTAL_AMOUNT')).toBeTrue();
  });

  it('năm, mã/ID, số hiệu, vị trí hoặc rỗng ⇒ giữ nguyên', () => {
    expect(isGroupedNumberKey('PLAN_YEAR')).toBeFalse();
    expect(isGroupedNumberKey('ORG_UNIT_ID')).toBeFalse();
    expect(isGroupedNumberKey('IE_BATCH_NO')).toBeFalse();
    expect(isGroupedNumberKey('NH_SELECTED_LOCATION')).toBeFalse();
    expect(isGroupedNumberKey('')).toBeFalse();
    expect(isGroupedNumberKey(null)).toBeFalse();
  });
});

describe('isPlainNumberText', () => {
  it('chỉ nhận chuỗi số thuần', () => {
    expect(isPlainNumberText('100000')).toBeTrue();
    expect(isPlainNumberText('-12.5')).toBeTrue();
    expect(isPlainNumberText('1.500.000')).toBeFalse();
    expect(isPlainNumberText('Ngăn A1')).toBeFalse();
    expect(isPlainNumberText('')).toBeFalse();
  });
});

import { buildLayoutSegments } from './document-form-layout.util';

describe('buildLayoutSegments — khối trộn trường + nhiều lưới (29/10)', () => {
  type Item = { key: string; group: string; order: number; groupLabel: string };
  const item = (key: string, group: string, order: number): Item => ({ key, group, order, groupLabel: group });
  const grid = (gridKey: string, sectionCode: string | null, orderInSection: number | null = null, sortOrder?: number) => ({
    gridKey,
    sectionCode,
    orderInSection,
    sortOrder,
  });
  const sections = [
    { sectionCode: 'INFO', sortOrder: 1, sectionName: 'Thông tin' },
    { sectionCode: 'QUALITY', sortOrder: 2, sectionName: 'CHỈ SỐ CHẤT LƯỢNG' },
    { sectionCode: 'SIGN', sortOrder: 3, sectionName: 'Ký' },
  ];
  const shape = (segs: ReturnType<typeof buildLayoutSegments<Item, ReturnType<typeof grid>>>) =>
    segs.map((s) =>
      s.kind === 'form'
        ? `form[${s.items.map((i) => `${i.key}${i.groupLabel ? '' : '-'}`).join(',')}]`
        : s.kind === 'title'
          ? `title:${s.title}`
          : `grid:${s.grid.gridKey}${s.blockGridKeys.length !== 1 ? '+' : ''}`,
    );

  it('ảnh mẫu: thanh tổng hợp + 1 lưới tách nhóm — tiêu đề khối là đoạn riêng, trường bỏ nhãn, lưới không lặp tên', () => {
    const items = [item('CONTRACT_NO', 'INFO', 1), item('CRITERIA_SUMMARY', 'QUALITY', 2), item('SIGNER', 'SIGN', 3)];
    const out = buildLayoutSegments(items, [grid('CRITERIA', 'QUALITY', null, 2)], sections);
    expect(shape(out)).toEqual(['form[CONTRACT_NO]', 'title:CHỈ SỐ CHẤT LƯỢNG', 'form[CRITERIA_SUMMARY-]', 'grid:CRITERIA', 'form[SIGNER]']);
  });

  it('khối mở đầu bằng lưới: đoạn tiêu đề; 2 lưới thì hiện tên từng lưới; trường sau lưới mất nhãn nhóm', () => {
    const items = [item('NOTE', 'QUALITY', 9)];
    const out = buildLayoutSegments(items, [grid('SENSORY', 'QUALITY', 0, 2), grid('TECH', 'QUALITY', 0, 2)], sections);
    expect(shape(out)).toEqual(['title:CHỈ SỐ CHẤT LƯỢNG', 'grid:SENSORY+', 'grid:TECH+', 'form[NOTE-]']);
  });

  it('vị trí trong khối đếm theo thứ hạng trường của khối, không theo order toàn form', () => {
    const items = [item('A', 'QUALITY', 40), item('B', 'QUALITY', 41), item('C', 'QUALITY', 42)];
    const out = buildLayoutSegments(items, [grid('G', 'QUALITY', 1, 2), grid('H', 'QUALITY', null, 2)], sections);
    expect(shape(out)).toEqual(['title:CHỈ SỐ CHẤT LƯỢNG', 'form[A-]', 'grid:G+', 'form[B-,C-]', 'grid:H+']);
  });

  it('thẻ xem trước đi liền ô cha, không tính vào vị trí lưới', () => {
    const items = [item('A', 'QUALITY', 1), item('B', 'QUALITY', 2), item('__PREVIEW_CARD_B', 'QUALITY', 2.01), item('C', 'QUALITY', 3)];
    const out = buildLayoutSegments(items, [grid('G', 'QUALITY', 2, 2)], sections);
    expect(shape(out)).toEqual(['title:CHỈ SỐ CHẤT LƯỢNG', 'form[A-,B-,__PREVIEW_CARD_B-]', 'grid:G', 'form[C-]']);
  });

  it('khối chỉ có 1 lưới vẽ như cũ (thẻ lưới mang tên), xếp đúng SORT_ORDER khối', () => {
    const items = [item('CONTRACT_NO', 'INFO', 1), item('SIGNER', 'SIGN', 2)];
    const out = buildLayoutSegments(items, [grid('GOODS', 'QUALITY', null, 2)], sections);
    expect(shape(out)).toEqual(['form[CONTRACT_NO]', 'grid:GOODS+', 'form[SIGNER]']);
  });

  it('lưới không thuộc khối nào xếp theo sortOrder riêng, trống thì cuối form', () => {
    const items = [item('CONTRACT_NO', 'INFO', 1)];
    const out = buildLayoutSegments(items, [grid('LOOSE', null), grid('FIRST', null, null, 0)], sections);
    expect(shape(out)).toEqual(['grid:FIRST+', 'form[CONTRACT_NO]', 'grid:LOOSE+']);
  });

  it('khối có lưới: đoạn tiêu đề mang trường + lưới của khối để workspace quyết định ẩn/hiện', () => {
    const items = [item('CRITERIA_SUMMARY', 'QUALITY', 2)];
    const title = buildLayoutSegments(items, [grid('CRITERIA', 'QUALITY', null, 2)], sections).find((s) => s.kind === 'title');
    expect(title?.kind === 'title' ? [title.gridKeys, title.items.map((i) => i.key)] : null).toEqual([['CRITERIA'], ['CRITERIA_SUMMARY']]);
  });

  it('khối chỉ có trường giữ nhãn nhóm của thư viện form, không có đoạn tiêu đề', () => {
    const out = buildLayoutSegments([item('A', 'INFO', 1), item('B', 'INFO', 2)], [], sections);
    expect(shape(out)).toEqual(['form[A,B]']);
  });
});
