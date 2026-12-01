/** Mã Loại kiểm tra Định kỳ / Đột xuất (`DOC_HEADER.INSPECTION_KIND`) — chỉ hai loại này có thời gian kiểm tra. */
const KIND_PERIODIC = '2';
const KIND_AD_HOC = '3';

/** Khóa ô "Quý" / "Thời gian kiểm tra" (ngày) ở đầu form của biên bản, phiếu QLCL Lương thực, Muối. */
export const INSPECTION_PERIOD_NO_FIELD = 'INSPECTION_PERIOD_NO';
export const INSPECTION_FROM_DATE_FIELD = 'INSPECTION_FROM_DATE';

/**
 * Giá trị điền sẵn cho thời gian kiểm tra khi lập mới từ màn Kiểm tra chất lượng (MD Tổng quan §1.1: form lấy Quý / ngày
 * đang chọn ở thanh lọc đầu màn): Định kỳ ⇒ Quý `1`..`4`, Đột xuất ⇒ ngày `yyyy-MM-dd`. Giá trị sai định dạng, hoặc không
 * thuộc Loại kiểm tra đang chọn, bị bỏ — form giữ mặc định của cấu hình thay vì nhận rác từ URL.
 */
export function inspectionTimePrefill(
  kind: string | null | undefined,
  periodNo: string | null | undefined,
  date: string | null | undefined,
): Record<string, string> {
  const quarter = periodNo?.trim() ?? '';
  const day = date?.trim() ?? '';
  if (kind === KIND_PERIODIC && /^[1-4]$/.test(quarter)) {
    return { [INSPECTION_PERIOD_NO_FIELD]: quarter };
  }
  if (kind === KIND_AD_HOC && /^\d{4}-\d{2}-\d{2}$/.test(day)) {
    return { [INSPECTION_FROM_DATE_FIELD]: day };
  }
  return {};
}

/** Ô thời gian kiểm tra của một Loại kiểm tra: Định kỳ ⇒ Quý, Đột xuất ⇒ ngày kiểm tra; loại khác không có ô nào. */
export function inspectionTimeKeys(kind: string | null | undefined): string[] {
  if (kind === KIND_PERIODIC) {
    return [INSPECTION_PERIOD_NO_FIELD];
  }
  return kind === KIND_AD_HOC ? [INSPECTION_FROM_DATE_FIELD] : [];
}

/** Nhóm hàng của màn QLCL có thanh lọc Loại kiểm tra (Lương thực, Muối, Vật tư - thiết bị); Kho chưa áp dụng. */
const INSPECTION_FILTER_GROUPS: ReadonlySet<string> = new Set(['LT', 'MUOI', 'VT']);

/** Form mở từ màn QLCL Lương thực / Muối / Vật tư (`?entrySource=QUALITY&goodsGroup=LT|MUOI|VT`), không phải từ menu hay cây tiến trình? */
export function isInspectionFilterEntry(
  entrySource: string | null | undefined,
  goodsGroup: string | null | undefined,
): boolean {
  return (
    entrySource?.trim().toUpperCase() === 'QUALITY' &&
    INSPECTION_FILTER_GROUPS.has(goodsGroup?.trim().toUpperCase() ?? '')
  );
}
