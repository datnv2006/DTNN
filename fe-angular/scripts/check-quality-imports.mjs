/**
 * Soát nhanh phân hệ Quản lý chất lượng khi CHƯA cài `node_modules` (không chạy được `ng build`).
 *
 * Kiểm 3 thứ dễ sai nhất khi dựng nhiều file một lượt:
 *  1. Import tương đối trỏ tới file không tồn tại;
 *  2. `templateUrl` / `styleUrl` trỏ tới file không tồn tại;
 *  3. Khóa i18n dùng trong template nhưng chưa khai trong `vi.json`.
 *
 * KHÔNG thay thế `ng build` — chỉ bắt lớp lỗi đường dẫn/khóa, không kiểm kiểu dữ liệu.
 *
 * Chạy: `node scripts/check-quality-imports.mjs` từ thư mục `fe-angular`.
 */
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';

const ROOT = 'projects/dtnn/src/app/features/quality';
const VI = JSON.parse(readFileSync('projects/dtnn/public/translate/vi.json', 'utf8'));

/** Duyệt đệ quy, trả về mọi file khớp phần mở rộng. */
function walk(dir, exts) {
  const out = [];
  for (const name of readdirSync(dir)) {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) {
      out.push(...walk(path, exts));
    } else if (exts.some((ext) => name.endsWith(ext))) {
      out.push(path);
    }
  }
  return out;
}

/** Import tương đối có thể là `.ts`, thư mục có `index.ts`, hoặc `.scss` (partial `_x.scss`). */
function resolvesTo(fromFile, spec) {
  const base = resolve(dirname(fromFile), spec);
  const candidates = [
    `${base}.ts`,
    `${base}.scss`,
    join(base, 'index.ts'),
    base,
    // SCSS partial: `shared/styles/quality-list` -> `shared/styles/_quality-list.scss`
    join(dirname(base), `_${base.split(/[\\/]/).pop()}.scss`),
  ];
  return candidates.some((candidate) => existsSync(candidate));
}

const errors = [];

// 1 + 2: đường dẫn trong file .ts
for (const file of walk(ROOT, ['.ts'])) {
  const src = readFileSync(file, 'utf8');

  for (const match of src.matchAll(/from\s+'(\.[^']+)'/g)) {
    if (!resolvesTo(file, match[1])) {
      errors.push(`${file}: import không tồn tại -> ${match[1]}`);
    }
  }
  for (const match of src.matchAll(/(?:templateUrl|styleUrl):\s*'(\.[^']+)'/g)) {
    if (!existsSync(resolve(dirname(file), match[1]))) {
      errors.push(`${file}: template/style không tồn tại -> ${match[1]}`);
    }
  }
}

// 1: đường dẫn @use trong file .scss
for (const file of walk(ROOT, ['.scss'])) {
  const src = readFileSync(file, 'utf8');
  for (const match of src.matchAll(/@use\s+'(\.[^']+)'/g)) {
    if (!resolvesTo(file, match[1])) {
      errors.push(`${file}: @use không tồn tại -> ${match[1]}`);
    }
  }
}

// 3: khóa i18n dùng trong template
function hasKey(key) {
  return key.split('.').reduce((node, part) => (node && typeof node === 'object' ? node[part] : undefined), VI) !== undefined;
}

const missingKeys = new Set();
for (const file of walk(ROOT, ['.html'])) {
  const src = readFileSync(file, 'utf8');
  for (const match of src.matchAll(/'([A-Za-z][\w.]*)'\s*\|\s*translate/g)) {
    const key = match[1];
    // Khóa cấp 1 (EMPTY_RECORD) và khóa dựng động bỏ qua.
    if (!key.includes('.') || hasKey(key)) {
      continue;
    }
    missingKeys.add(`${key}  (${file})`);
  }
}

for (const key of [...missingKeys].sort()) {
  errors.push(`thiếu khóa i18n: ${key}`);
}

if (errors.length) {
  console.error(`✗ ${errors.length} vấn đề:`);
  for (const error of errors) {
    console.error(`  - ${error}`);
  }
  process.exit(1);
}
console.log('✓ Đường dẫn import/template/style và khóa i18n đều hợp lệ.');
