/**
 * Chặn lỗi "sang trang 2 mà STT vẫn bắt đầu từ 1" ở màn danh sách.
 *
 * `cdtnn-table` tính STT = rowIndex + 1 + currentPage * itemPerPage, với `currentPage` 0-based (mặc định 0).
 * Màn đặt `paginator: false` rồi tự ghép `<cdtnn-paginator>` bên ngoài thì bảng KHÔNG biết đang ở trang nào —
 * phải truyền `[currentPage]` (0-based) + `[itemPerPage]` cho `<cdtnn-table>`. Quên là STT sai, không báo lỗi gì
 * (09/10/2026 dính 25 màn — MR !282).
 *
 * Luật: file template có `<cdtnn-paginator>` VÀ bảng bật STT (`isShowOrder: true`, ở template hoặc ở file `.ts`
 * cùng tên) thì phải có cả `[currentPage]=` lẫn `[itemPerPage]=`. Bảng KHÔNG phân trang (không có
 * `<cdtnn-paginator>`) thì bỏ qua — hiện toàn bộ dòng nên STT luôn đúng.
 *
 * Quy đổi theo cách store của màn đếm trang (khuôn: goods-category-list, ap-domain-list):
 *   store 0-based → [currentPage]="facade.currentPage()"      · paginator nhận currentPage() + 1
 *   store 1-based → [currentPage]="facade.currentPage() - 1"  · paginator nhận currentPage()
 *
 * Trường hợp đặc biệt (vd 1 file có bảng phân trang không STT + bảng khác có STT không phân trang):
 * thêm comment `stt-check-ignore` vào template để bỏ qua.
 *
 * Chạy: `node scripts/check-stt-paging.mjs` từ thư mục `fe-angular` (đã nằm trong `npm run lint`).
 */
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';

const ROOT = 'projects';
const SKIP_DIRS = new Set(['node_modules', 'dist', '.angular']);
const STT_ON = /isShowOrder\s*:\s*true|\[isShowOrder\]\s*=\s*"true"/;

/** Duyệt đệ quy, trả về mọi file `.html` / `.ts` (bỏ spec). */
function walk(dir) {
  const out = [];
  for (const name of readdirSync(dir)) {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) {
      if (!SKIP_DIRS.has(name)) out.push(...walk(path));
    } else if ((name.endsWith('.html') || name.endsWith('.ts')) && !name.endsWith('.spec.ts')) {
      out.push(path);
    }
  }
  return out;
}

const errors = [];
for (const file of walk(ROOT)) {
  const src = readFileSync(file, 'utf8');
  if (!src.includes('<cdtnn-paginator') || src.includes('stt-check-ignore')) continue;

  // Cấu hình cột/props có thể khai ở file .ts cùng tên với template.
  const sibling = file.endsWith('.html') ? file.replace(/\.html$/, '.ts') : null;
  const siblingSrc = sibling && existsSync(sibling) ? readFileSync(sibling, 'utf8') : '';
  if (!STT_ON.test(src) && !STT_ON.test(siblingSrc)) continue;

  const missing = ['[currentPage]=', '[itemPerPage]='].filter((attr) => !src.includes(attr));
  if (missing.length) errors.push(`  ${file.replace(/\\/g, '/')}  — thiếu ${missing.join(', ')} trên <cdtnn-table>`);
}

if (errors.length) {
  console.error(
    `\n[check-stt-paging] ${errors.length} màn bật STT + <cdtnn-paginator> nhưng không truyền trang cho bảng ` +
      `⇒ sang trang 2 STT vẫn bắt đầu từ 1:\n${errors.join('\n')}\n` +
      '  Sửa: thêm [currentPage]="facade.currentPage()" (store 0-based; 1-based thì "- 1") và ' +
      '[itemPerPage]="facade.pageSize()" vào <cdtnn-table>. Chi tiết: đầu file scripts/check-stt-paging.mjs\n',
  );
  process.exit(1);
}
console.log('[check-stt-paging] OK');
