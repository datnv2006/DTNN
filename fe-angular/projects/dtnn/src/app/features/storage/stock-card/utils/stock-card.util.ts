import { fromApiDate } from '@utils/format-date';
import moment from 'moment';

/**
 * Thời điểm kiểm kê hiển thị `dd/MM/yyyy HH:mm` (tài liệu the-kiem-ke.md) — `formatDate(…, true)`
 * dùng chung toàn app có thêm giây nên không dùng được.
 */
export const formatDateTimeMinute = (value?: string | null): string => {
  const date = fromApiDate(value);
  return date ? moment(date).format('DD/MM/YYYY HH:mm') : '';
};

/** Số lượng kiểu vi-VN (dấu chấm hàng nghìn, phẩy thập phân) — bản in và cột Số lượng tồn. */
export const formatQty = (value?: number | null): string =>
  value == null ? '' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 3 });
