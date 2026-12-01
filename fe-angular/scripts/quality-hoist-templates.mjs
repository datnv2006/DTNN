/**
 * Đưa các `<ng-template #...>` của màn danh sách RA NGOÀI khối `@if (facade.viewMode() === 'list')`.
 *
 * LÝ DO — lỗi thật, không phải dọn dẹp:
 * `@ViewChild('actionColTemplate', { static: true })` chỉ phân giải được template nằm NGOÀI mọi
 * khối điều kiện. Khi chuyển form từ popup sang trang, toàn bộ vùng danh sách bị bọc trong `@if`,
 * kéo theo các `<ng-template>` vào trong -> `static: true` trả `undefined` -> `customTemplate` của
 * cột là `undefined` -> mọi cột có template (Thao tác, Ngày, Trạng thái, link Số chứng từ…) hiện
 * trống trơn, không có nút nào.
 *
 * `<ng-template>` tự nó không render gì, và bảng nhận TemplateRef qua cấu hình cột chứ không qua
 * chiếu nội dung theo tên, nên đặt ở gốc component là an toàn.
 *
 * Chạy: `node scripts/quality-hoist-templates.mjs` từ thư mục `fe-angular`.
 */
import { readFileSync, writeFileSync } from 'node:fs';

const FILES = [
  'criteria/pages/criteria-list/criteria-list.component.html',
  'maintenance/pages/maintenance-list/maintenance-list.component.html',
  'warehouse-inspection/pages/warehouse-inspection-list/warehouse-inspection-list.component.html',
  'preservation-book/pages/preservation-book-list/preservation-book-list.component.html',
  'inspection/pages/inspection-page/inspection-page.component.html',
].map((p) => `projects/dtnn/src/app/features/quality/${p}`);

/** Cắt các khối `<ng-template #...> … </ng-template>` ở mọi cấp, trả về phần còn lại + danh sách khối. */
function extractTemplates(html) {
  const blocks = [];
  let out = '';
  let i = 0;
  while (i < html.length) {
    const start = html.indexOf('<ng-template #', i);
    if (start < 0) {
      out += html.slice(i);
      break;
    }
    out += html.slice(i, start);

    // Tìm `</ng-template>` khớp, có tính lồng nhau.
    let depth = 0;
    let cursor = start;
    let end = -1;
    while (cursor < html.length) {
      const open = html.indexOf('<ng-template', cursor + 1);
      const close = html.indexOf('</ng-template>', cursor + 1);
      if (close < 0) {
        break;
      }
      if (open >= 0 && open < close) {
        depth += 1;
        cursor = open;
        continue;
      }
      if (depth === 0) {
        end = close + '</ng-template>'.length;
        break;
      }
      depth -= 1;
      cursor = close;
    }
    if (end < 0) {
      out += html.slice(start);
      break;
    }
    blocks.push(html.slice(start, end).trim());
    i = end;
    // Nuốt luôn dòng trống thừa để lại.
    while (html[i] === '\n' && html[i + 1] === '\n') {
      i += 1;
    }
  }
  return { html: out, blocks };
}

for (const file of FILES) {
  const before = readFileSync(file, 'utf8');
  if (before.includes('<!-- Template cột dùng chung')) {
    console.log(`${file}: đã hoist trước đó, bỏ qua`);
    continue;
  }
  const { html, blocks } = extractTemplates(before);
  if (!blocks.length) {
    console.log(`${file}: ❌ không tìm thấy ng-template`);
    continue;
  }

  // Chèn trước thẻ `</div>` gốc cuối file.
  const lastDiv = html.lastIndexOf('</div>');
  if (lastDiv < 0) {
    console.log(`${file}: ❌ không thấy thẻ đóng gốc`);
    continue;
  }
  const hoisted =
    '\n  <!-- Template cột dùng chung — PHẢI nằm ngoài @if ở trên: `@ViewChild(..., { static: true })`\n' +
    '       không phân giải được template bên trong khối điều kiện, cột sẽ hiện trống. -->\n' +
    blocks.map((b) => `  ${b.replace(/\n/g, '\n')}`).join('\n\n') +
    '\n';

  const out = `${html.slice(0, lastDiv)}${hoisted}${html.slice(lastDiv)}`;
  writeFileSync(file, out.replace(/\n{3,}/g, '\n\n'), 'utf8');
  console.log(`${file}: ✓ đưa ${blocks.length} template ra ngoài @if`);
}
