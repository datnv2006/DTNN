/**
 * Dòng lưới dựng sẵn khi **Thêm mới** chứng từ xuất hàng (checklist xuất hàng 7.2, 8.1). Chỉ áp khi lưới đang trống và là
 * bản ghi chưa lưu — báo cáo / biên bản đã lưu hiện đúng các dòng đã lưu (md BCKQ:163, 21/10/2026).
 */

type Row = Record<string, string>;

/** Biên bản xác định hao - dôi: 7 dòng Thành phần theo Mẫu 17 - KTBQ, chỉ điền Chức vụ, chưa chọn người (bien-ban-hao-doi.md:170-175). */
const BBHD_MEMBERS: readonly Row[] = [
  // A. Chi cục
  { MEMBER_POSITION: 'Phó Chi cục trưởng' },
  { MEMBER_POSITION: 'Kế toán trưởng' },
  { MEMBER_POSITION: 'Trưởng phòng KTBQ' },
  { MEMBER_POSITION: 'Kỹ thuật viên bảo quản (P.KTBQ)' },
  // B. Điểm kho
  { MEMBER_POSITION: 'Phó trưởng Điểm kho, phụ trách' },
  { MEMBER_POSITION: 'Kỹ thuật viên bảo quản (điểm kho)' },
  { MEMBER_POSITION: 'Thủ kho' },
];

/** Báo cáo kết quả: bảng đính kèm Thêm mới khởi tạo 3 dòng (bao-cao-ket-qua.md:163, BA 21/10). */
const BCKQ_ATTACHMENTS: readonly Row[] = [
  { ATTACH_NOTE: 'Quyết định giao nhiệm vụ xuất hàng' },
  { ATTACH_NOTE: 'Hợp đồng mua bán số 01/HĐMB' },
  { ATTACH_NOTE: 'Biên bản kiểm nghiệm chất lượng' },
];

const PREFILL: Record<string, Record<string, readonly Row[]>> = {
  BBHD: { MEMBERS: BBHD_MEMBERS },
  BCKQ: { ATTACHMENT: BCKQ_ATTACHMENTS },
};

/**
 * Dòng dựng sẵn cho lưới `gridKey` của `docCode` (bản sao, sửa không đụng hằng); rỗng khi không có cấu hình. Chỉ chiều xuất —
 * chiều nhập có Báo cáo kết quả riêng, không dựng sẵn.
 */
export function prefilledGridRows(direction: string, docCode: string | null | undefined, gridKey: string): Row[] {
  if (direction.trim().toLowerCase() !== 'export') {
    return [];
  }
  const rows = PREFILL[(docCode ?? '').trim().toUpperCase()]?.[gridKey.trim().toUpperCase()] ?? [];
  return rows.map((row) => ({ ...row }));
}

/** Khai báo lưới đủ để biết lưới có đúng 1 dòng cố định không (DOC_TYPE_GRID). */
export interface FixedRowGridDef {
  minRows?: number | null;
  maxRows?: number | null;
  sourceKind?: string | null;
  cols?: ReadonlyArray<{ fieldKey: string }> | null;
}

/**
 * Lưới ĐÚNG 1 dòng cố định theo cấu hình: `MIN_ROWS = MAX_ROWS = 1`, nhập tay (không `SOURCE_KIND = SQL` — lưới có nguồn tự sinh
 * dòng). Vd Phiếu nhập kho: 1 mặt hàng / phiếu (phieu-nhap-kho.md). Màn Thêm mới dựng sẵn dòng trống, ẩn Thêm dòng / Xóa dòng —
 * cấu hình `ALLOW_ADD_ROW = 0` chỉ an toàn khi FE đã tự dựng dòng (A#16).
 */
export function isFixedSingleRowGrid(grid: FixedRowGridDef | null | undefined): boolean {
  return (
    !!grid &&
    Number(grid.minRows) === 1 &&
    Number(grid.maxRows) === 1 &&
    (grid.sourceKind ?? '').trim().toUpperCase() !== 'SQL'
  );
}

/** Dòng trống (mọi cột = '') cho lưới 1 dòng cố định khi Thêm mới; lưới khác ⇒ `[]`. */
export function fixedSingleRow(grid: FixedRowGridDef | null | undefined): Row[] {
  if (!isFixedSingleRowGrid(grid)) {
    return [];
  }
  return [Object.fromEntries((grid?.cols ?? []).map((col) => [col.fieldKey, '']))];
}
