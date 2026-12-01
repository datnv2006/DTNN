/**
 * Hàm loại bỏ dấu tiếng Việt để tìm kiếm không dấu trên cây kho và ô tìm nhanh.
 */
export function removeAccents(str: string | null | undefined): string {
  if (!str) {
    return '';
  }
  return str
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .toLowerCase()
    .trim();
}
