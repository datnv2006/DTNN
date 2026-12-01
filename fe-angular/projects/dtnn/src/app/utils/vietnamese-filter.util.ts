import { inject, provideEnvironmentInitializer } from '@angular/core';
import { FilterService } from 'primeng/api';

/**
 * Loại bỏ dấu tiếng Việt chuẩn (hỗ trợ cả NFD Unicode và đ/Đ).
 * Kết quả được chuyển về chữ thường và trim khoảng trắng 2 đầu.
 */
export const stripVietnameseAccents = (value?: string | null): string => {
  if (!value) {
    return '';
  }
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim();
};

/** Chuyển giá trị bất kỳ thành chuỗi để so khớp; object không rơi về "[object Object]". */
const toText = (v: unknown): string => {
  if (v instanceof Date) {
    return v.toString();
  }
  if (Array.isArray(v)) {
    return v.join(',');
  }
  return typeof v === 'object' && v !== null ? JSON.stringify(v) : String(v);
};

/**
 * Đăng ký vào FilterService của PrimeNG các luật so khớp không phân biệt dấu tiếng Việt
 * và không phân biệt hoa/thường cho các match mode: contains, startsWith, endsWith, notContains, equals.
 */
export function setupVietnameseFilter(filterService: FilterService): void {
  filterService.register('contains', (value: unknown, filter: unknown): boolean => {
    if (filter === undefined || filter === null || (typeof filter === 'string' && filter.trim() === '')) {
      return true;
    }
    if (value === undefined || value === null) {
      return false;
    }
    const filterStr = stripVietnameseAccents(toText(filter));
    const valueStr = stripVietnameseAccents(toText(value));
    return valueStr.includes(filterStr);
  });

  filterService.register('startsWith', (value: unknown, filter: unknown): boolean => {
    if (filter === undefined || filter === null || (typeof filter === 'string' && filter.trim() === '')) {
      return true;
    }
    if (value === undefined || value === null) {
      return false;
    }
    const filterStr = stripVietnameseAccents(toText(filter));
    const valueStr = stripVietnameseAccents(toText(value));
    return valueStr.startsWith(filterStr);
  });

  filterService.register('endsWith', (value: unknown, filter: unknown): boolean => {
    if (filter === undefined || filter === null || (typeof filter === 'string' && filter.trim() === '')) {
      return true;
    }
    if (value === undefined || value === null) {
      return false;
    }
    const filterStr = stripVietnameseAccents(toText(filter));
    const valueStr = stripVietnameseAccents(toText(value));
    return valueStr.endsWith(filterStr);
  });

  filterService.register('notContains', (value: unknown, filter: unknown): boolean => {
    if (filter === undefined || filter === null || (typeof filter === 'string' && filter.trim() === '')) {
      return true;
    }
    if (value === undefined || value === null) {
      return false;
    }
    const filterStr = stripVietnameseAccents(toText(filter));
    const valueStr = stripVietnameseAccents(toText(value));
    return !valueStr.includes(filterStr);
  });

  filterService.register('equals', (value: unknown, filter: unknown): boolean => {
    if (filter === undefined || filter === null || (typeof filter === 'string' && filter.trim() === '')) {
      return true;
    }
    if (value === undefined || value === null) {
      return false;
    }
    const filterStr = stripVietnameseAccents(toText(filter));
    const valueStr = stripVietnameseAccents(toText(value));
    return valueStr === filterStr;
  });
}

/**
 * Provider khởi tạo bộ lọc tiếng Việt không dấu cho toàn ứng dụng.
 */
export function provideVietnameseFilter() {
  return provideEnvironmentInitializer(() => {
    const filterService = inject(FilterService);
    setupVietnameseFilter(filterService);
  });
}
