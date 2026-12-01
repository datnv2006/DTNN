/** Kích thước vùng nội dung một trang A4 dọc (px, 96dpi) sau khi trừ lề cửa sổ in (`body { margin: 24px }`) và lề trình duyệt. */
const A4_CONTENT_WIDTH = 746;
const A4_CONTENT_HEIGHT = 1000;

/**
 * Ước lượng số trang của bản in: quy chiều cao tờ đang hiển thị về bề rộng A4 rồi chia cho chiều cao một trang.
 * Chỉ là ước lượng — số trang thật do trình duyệt chia khi in.
 */
export const estimatePrintPages = (sheet: HTMLElement): number => {
  const width = sheet.clientWidth || A4_CONTENT_WIDTH;
  const heightOnA4 = sheet.scrollHeight * (A4_CONTENT_WIDTH / width);
  return Math.max(1, Math.ceil(heightOnA4 / A4_CONTENT_HEIGHT));
};

/** Số trang ghi trên văn bản, 2 chữ số như prototype ("01"). */
export const formatPageCount = (pages: number): string => String(pages).padStart(2, '0');
