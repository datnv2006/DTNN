import { canCreateInList, isProcessedAtListCol, isStatusListCol } from './document-list.const';

describe('document-list.const', () => {
  describe('canCreateInList', () => {
    it('xuất hàng: có Thêm mới ở mọi loại chứng từ, trừ Quyết định (do cấp trên ban hành)', () => {
      expect(canCreateInList('export', 'ORDER')).toBe(true);
      expect(canCreateInList('export', null)).toBe(true);
      expect(canCreateInList('export', 'DECISION')).toBe(false);
      expect(canCreateInList('export', ' decision ')).toBe(false);
    });

    it('nhập hàng: không có Thêm mới', () => {
      expect(canCreateInList('import', 'ORDER')).toBe(false);
      expect(canCreateInList('import', 'DECISION')).toBe(false);
    });
  });

  describe('isStatusListCol', () => {
    it('nhận ra khoá trạng thái đã có cột Trạng thái riêng (không phân biệt hoa thường, khoảng trắng)', () => {
      expect(isStatusListCol('APPROVAL_STATUS')).toBe(true);
      expect(isStatusListCol(' execution_status ')).toBe(true);
    });

    it('khoá khác — kể cả trạng thái nghiệp vụ khác — vẫn là cột cấu hình bình thường', () => {
      expect(isStatusListCol('DOC_NO')).toBe(false);
      expect(isStatusListCol('CATALOG_STATUS')).toBe(false);
      expect(isStatusListCol(null)).toBe(false);
      expect(isStatusListCol(undefined)).toBe(false);
    });
  });

  describe('isProcessedAtListCol', () => {
    it('chỉ khoá PROCESSED_AT (không phân biệt hoa thường, khoảng trắng)', () => {
      expect(isProcessedAtListCol(' processed_at ')).toBe(true);
      expect(isProcessedAtListCol('APPROVAL_STATUS')).toBe(false);
      expect(isProcessedAtListCol(null)).toBe(false);
    });
  });
});

import {
  DECISION_EXPORT_PAGE_SIZE_OPTIONS,
  DOCUMENT_LIST_PAGE_SIZE_OPTIONS,
  cellMaxCharsFor,
  pageSizeOptionsFor,
  truncateCell,
} from './document-list.const';

describe('Danh sách Quyết định xuất hàng — phân trang và Trích yếu (md §4.1)', () => {
  it('phân trang 5/10/20/50 chỉ cho Quyết định chiều xuất; nhập và chứng từ khác giữ bộ chung', () => {
    expect(pageSizeOptionsFor('export', 'DECISION').map((o) => o.value)).toEqual([5, 10, 20, 50]);
    expect(pageSizeOptionsFor('export', ' decision ')).toBe(DECISION_EXPORT_PAGE_SIZE_OPTIONS);
    expect(pageSizeOptionsFor('import', 'DECISION')).toBe(DOCUMENT_LIST_PAGE_SIZE_OPTIONS);
    expect(pageSizeOptionsFor('export', 'EXPORT_DOC')).toBe(DOCUMENT_LIST_PAGE_SIZE_OPTIONS);
    expect(pageSizeOptionsFor('export', null)).toBe(DOCUMENT_LIST_PAGE_SIZE_OPTIONS);
  });

  it('chỉ Trích yếu của Quyết định xuất bị giới hạn 30 ký tự', () => {
    expect(cellMaxCharsFor('export', 'DECISION', 'ABSTRACT')).toBe(30);
    expect(cellMaxCharsFor('export', 'DECISION', 'abstract')).toBe(30);
    expect(cellMaxCharsFor('export', 'DECISION', 'DECISION_NO')).toBeNull();
    expect(cellMaxCharsFor('import', 'DECISION', 'ABSTRACT')).toBeNull();
    expect(cellMaxCharsFor('export', 'EXPORT_DOC', 'ABSTRACT')).toBeNull();
  });

  it('truncateCell: cắt đúng 30 ký tự kèm "…", ngắn hơn hoặc không giới hạn thì giữ nguyên', () => {
    const long = 'V/v giao nhiệm vụ xuất gạo hỗ trợ học sinh năm học 2026 - 2027';
    const cut = truncateCell(long, 30);

    expect(cut.truncated).toBeTrue();
    expect(cut.text).toBe('V/v giao nhiệm vụ xuất gạo hỗ…');
    expect(truncateCell('Trích yếu ngắn', 30)).toEqual({ text: 'Trích yếu ngắn', truncated: false });
    expect(truncateCell('x'.repeat(30), 30).truncated).toBeFalse();
    expect(truncateCell(long, null)).toEqual({ text: long, truncated: false });
  });
});

import { listColumnHeader } from './document-list.const';

describe('listColumnHeader — Tổng SL kèm đơn vị theo loại hàng (checklist xuất hàng 1.8)', () => {
  it('xuất hàng LXK / PXK / BBGN_X: Kg với Lương thực · Muối, Chiếc với Vật tư', () => {
    for (const code of ['LXK', 'PXK', 'BBGN_X']) {
      expect(listColumnHeader('export', code, 'TOTAL_QTY', 'Tổng SL', 'LT')).withContext(code).toBe('Tổng SL (Kg)');
      expect(listColumnHeader('export', code, 'TOTAL_QTY', 'Tổng SL', 'MUOI')).withContext(code).toBe('Tổng SL (Kg)');
      expect(listColumnHeader('export', code, 'TOTAL_QTY', 'Tổng SL', 'VT')).withContext(code).toBe('Tổng SL (Chiếc)');
    }
    expect(listColumnHeader('export', 'pxk', 'total_qty', 'Tổng SL', ' vt ')).toBe('Tổng SL (Chiếc)');
    expect(listColumnHeader('export', 'LXK', 'TOTAL_QTY', 'Tổng SL', null)).toBe('Tổng SL (Kg)');
  });

  it('giữ nguyên: chiều nhập, chứng từ / cột khác, nhãn đã có đơn vị (PHH)', () => {
    expect(listColumnHeader('import', 'LXK', 'TOTAL_QTY', 'Tổng SL', 'VT')).toBe('Tổng SL');
    expect(listColumnHeader('export', 'PHH', 'TOTAL_QTY', 'Tổng SL (Kg)', 'VT')).toBe('Tổng SL (Kg)');
    expect(listColumnHeader('export', 'PHH', 'TOTAL_QTY', 'Tổng SL', 'VT')).toBe('Tổng SL');
    expect(listColumnHeader('export', 'LXK', 'DOC_NO', 'Số lệnh', 'VT')).toBe('Số lệnh');
  });
});

describe('Trích yếu Báo cáo kết quả xuất hàng — 40 ký tự (checklist xuất hàng 8.4)', () => {
  it('BCKQ chiều xuất giới hạn 40 ký tự; Quyết định vẫn 30; chiều nhập và chứng từ khác không cắt', () => {
    expect(cellMaxCharsFor('export', 'REPORT', 'ABSTRACT', 'BCKQ')).toBe(40);
    expect(cellMaxCharsFor('export', null, 'abstract', ' bckq ')).toBe(40);
    expect(cellMaxCharsFor('export', 'DECISION', 'ABSTRACT', 'QDXH')).toBe(30);
    expect(cellMaxCharsFor('import', null, 'ABSTRACT', 'BCKQ')).toBeNull();
    expect(cellMaxCharsFor('export', null, 'ABSTRACT', 'LXK')).toBeNull();
    expect(cellMaxCharsFor('export', null, 'DOC_NO', 'BCKQ')).toBeNull();
    expect(cellMaxCharsFor('export', null, 'ABSTRACT')).toBeNull();
  });
});

import { canBulkDeleteInList, isBulkDeletableStatus, listCellFallbackKey, STATUS_TABS, statusTabsEnabled } from './document-list.const';

describe('Xóa nhiều dòng — danh sách xuất hàng (checklist xuất hàng 5.5)', () => {
  it('chỉ LXK / BKCH_X / BBGN_X / BBHD / BCKQ của chiều xuất có ô chọn', () => {
    for (const code of ['LXK', 'BKCH_X', 'BBGN_X', 'BBHD', 'BCKQ', ' bkch_x ']) {
      expect(canBulkDeleteInList('export', code)).withContext(code).toBeTrue();
      expect(canBulkDeleteInList('import', code)).withContext(`nhập ${code}`).toBeFalse();
    }
    for (const code of ['QDXH', 'PXK', 'PNK', null, undefined]) {
      expect(canBulkDeleteInList('export', code)).withContext(String(code)).toBeFalse();
    }
  });

  it('chỉ bản Dự thảo (hoặc chưa có trạng thái) tích chọn được — khớp BE chỉ cho xóa bản Dự thảo', () => {
    expect(isBulkDeletableStatus('DuThao')).toBeTrue();
    expect(isBulkDeletableStatus(null)).toBeTrue();
    expect(isBulkDeletableStatus('')).toBeTrue();
    for (const status of ['ChoDuyet', 'DaDuyet', 'TuChoi', 'DaHuy']) {
      expect(isBulkDeletableStatus(status)).withContext(status).toBeFalse();
    }
  });
});

describe('statusTabsEnabled — tab trạng thái kèm số đếm (md xuất hàng, checklist 4.2/7.5/8.4)', () => {
  it('chứng từ xuất mở độc lập có tab trạng thái', () => {
    for (const code of ['LXK', 'PXK', 'PHH', 'BBGN_X', 'BBHD', 'BCKQ', 'BBTK']) {
      expect(statusTabsEnabled('export', code, false)).withContext(code).toBeTrue();
    }
  });

  it('mở trong quy trình thì ẩn tab', () => {
    expect(statusTabsEnabled('export', 'PXK', true)).toBeFalse();
  });

  it('Bảng kê cân hàng, Quyết định và chiều nhập không có tab trạng thái', () => {
    expect(statusTabsEnabled('export', 'BKCH_X', false)).toBeFalse();
    expect(statusTabsEnabled('export', 'QDXH', false)).toBeFalse();
    expect(statusTabsEnabled('import', 'PXK', false)).toBeFalse();
    expect(statusTabsEnabled('export', null, false)).toBeFalse();
  });

  it('5 tab theo thứ tự md, Đã hủy chỉ nằm trong Tất cả', () => {
    expect(STATUS_TABS.map((tab) => tab.key)).toEqual(['ALL', 'DuThao', 'ChoDuyet', 'DaDuyet', 'TuChoi']);
  });
});

describe('listCellFallbackKey — BBHD Ngày lập trống hiện Ngày kết thúc xuất (md BBHD:130, checklist 7.5)', () => {
  it('chỉ cột Ngày lập của BBHD có khoá dự phòng', () => {
    expect(listCellFallbackKey('BBHD', 'DOC_DATE')).toBe('EXPORT_END_DATE');
    expect(listCellFallbackKey('bbhd', 'doc_date')).toBe('EXPORT_END_DATE');
    expect(listCellFallbackKey('BBHD', 'DOC_NO')).toBeNull();
    expect(listCellFallbackKey('PXK', 'DOC_DATE')).toBeNull();
    expect(listCellFallbackKey(null, 'DOC_DATE')).toBeNull();
  });
});
