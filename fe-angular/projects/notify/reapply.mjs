#!/usr/bin/env node
/**
 * Tái áp khai báo của app NOTIFY vào 4 file cấu hình do đối tác gửi.
 *
 * DÙNG KHI NÀO: sau mỗi lần copy base code mới của đối tác đè lên repo.
 * Bản mới của họ không có phần khai của app này, nên `ng build notify` sẽ báo project không tồn tại.
 *
 *   node projects/notify/reapply.mjs            # chèn lại + báo cáo
 *   node projects/notify/reapply.mjs --check    # chỉ kiểm, không sửa (dùng cho CI)
 *
 * Idempotent: chạy nhiều lần không nhân bản. Không chạm bất cứ thứ gì khác trong 4 file đó.
 *
 * VÌ SAO CẦN: `projects/notify/**` đã độc lập hoàn toàn (0 file đối tác trong bundle — kiểm bằng
 * `node projects/notify/../../_check-isolation.py`). Nhưng 4 file dưới đây là cấp workspace, đối
 * tác cũng gửi, nên copy đè là mất khai báo. Đây là toàn bộ phần còn phải làm tay.
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '..', '..');
const CHECK = process.argv.includes('--check');
const r = (f) => path.join(ROOT, f);
const read = (f) => fs.readFileSync(r(f), 'utf8');
const write = (f, s) => fs.writeFileSync(r(f), s, 'utf8');

const results = [];
const ok = (f, msg) => results.push({ f, state: 'ok', msg });
const fixed = (f, msg) => results.push({ f, state: 'fixed', msg });
const miss = (f, msg) => results.push({ f, state: 'missing', msg });

// ── 1. angular.json — block project "notify" ────────────────────────────────
const NOTIFY_PROJECT = {
  projectType: 'application',
  schematics: {
    '@schematics/angular:component': {
      style: 'scss', standalone: true, prefix: 'notify', changeDetection: 'OnPush',
    },
  },
  root: 'projects/notify',
  sourceRoot: 'projects/notify/src',
  prefix: 'notify',
  architect: {
    build: {
      builder: '@angular-devkit/build-angular:application',
      options: {
        outputPath: 'dist/notify',
        index: 'projects/notify/src/index.html',
        browser: 'projects/notify/src/main.ts',
        polyfills: ['zone.js'],
        tsConfig: 'projects/notify/tsconfig.app.json',
        inlineStyleLanguage: 'scss',
        stylePreprocessorOptions: { includePaths: ['projects/notify/src/scss/shared'] },
        assets: [{ glob: '**/*', input: 'projects/notify/public' }],
        styles: ['projects/notify/src/styles.scss', 'primeicons/primeicons.css'],
        scripts: [],
      },
      configurations: {
        production: {
          budgets: [
            { type: 'initial', maximumWarning: '1MB', maximumError: '5MB' },
            { type: 'anyComponentStyle', maximumWarning: '1MB', maximumError: '2MB' },
          ],
          fileReplacements: [{
            replace: 'projects/notify/src/environments/environment.ts',
            with: 'projects/notify/src/environments/environment.prd.ts',
          }],
          outputHashing: 'all', aot: true, optimization: true, statsJson: false, sourceMap: false,
        },
        development: { optimization: false, extractLicenses: false, sourceMap: true, statsJson: true },
      },
      defaultConfiguration: 'production',
    },
    serve: {
      builder: '@angular-devkit/build-angular:dev-server',
      configurations: {
        production: { buildTarget: 'notify:build:production' },
        development: { buildTarget: 'notify:build:development', proxyConfig: 'projects/notify/proxy.notify.json' },
      },
      defaultConfiguration: 'development',
    },
    'extract-i18n': { builder: '@angular-devkit/build-angular:extract-i18n' },
    test: {
      builder: '@angular-devkit/build-angular:karma',
      options: {
        polyfills: ['zone.js', 'zone.js/testing'],
        tsConfig: 'projects/notify/tsconfig.spec.json',
        inlineStyleLanguage: 'scss',
        stylePreprocessorOptions: { includePaths: ['projects/notify/src/scss/shared'] },
        assets: [{ glob: '**/*', input: 'projects/notify/public' }],
        styles: ['projects/notify/src/styles.scss'],
        scripts: [],
      },
    },
  },
};

{
  const f = 'angular.json';
  const j = JSON.parse(read(f));
  if (j.projects?.notify) {
    ok(f, 'block "notify" đã có');
  } else if (CHECK) {
    miss(f, 'THIẾU block project "notify" → ng build notify sẽ báo project không tồn tại');
  } else {
    // Chèn dạng TEXT, không round-trip cả file: angular.json gốc lẫn tab với 2-space,
    // round-trip sẽ chuẩn hoá toàn bộ và tạo diff 200+ dòng trên file của đối tác.
    let s = read(f);
    // git checkout / copy từ Windows có thể trả về CRLF. Dò xuống dòng thực tế rồi mới ghép —
    // hardcode '\n' là anchor không khớp và script âm thầm bỏ qua (đã dính khi tự test).
    const NL = s.includes('\r\n') ? '\r\n' : '\n';
    const block = JSON.stringify({ notify: NOTIFY_PROJECT }, null, 2)
      .replace(/^\{\n/, '').replace(/\n\}$/, '')
      .split('\n').map((l) => '  ' + l).join(NL);
    // Điểm chèn = dấu đóng của "projects" ngay trước "cli". Thụt lề gốc lẫn tab với 2-space.
    const re = new RegExp(String.raw`(${NL}(?:\t|  )\},${NL}(?:\t|  )"cli")`);
    const m = s.match(re);
    if (m) {
      s = s.replace(re, `,${NL}${block}$1`);
      JSON.parse(s);                       // chặn ghi ra file JSON hỏng
      write(f, s);
      fixed(f, 'đã chèn block project "notify"');
    } else { miss(f, 'không tìm được điểm chèn (kết thúc "projects" trước "cli")'); }
  }
}

// ── 2. package.json ─ 2 script cua app NOTIFY ────────────────────────
// KHONG khai dependency nao: app nay khong dung bpmn-js/file-saver (khac projects/dtnn).
{
  const f = 'package.json';
  const j = JSON.parse(read(f));
  const scripts = {
    'start:notify': 'ng serve notify --port 4402',
    'build:notify': 'ng build notify --configuration production',
  };
  const lacking = Object.keys(scripts).filter((k) => !j.scripts?.[k]);
  if (!lacking.length) { ok(f, '2 script đã có'); }
  else if (CHECK) { miss(f, `THIẾU: ${lacking.join(', ')}`); }
  else {
    Object.assign(j.scripts, scripts);
    write(f, JSON.stringify(j, null, '\t') + '\n');
    fixed(f, `đã thêm: ${lacking.join(', ')}`);
  }
}

// ── 3. tsconfig.json — resolveJsonModule ──────────────────────────────────
// KHÔNG cần alias @layout/* nữa: projects/notify/tsconfig.app.json tự khai paths trỏ bản copy.
{
  const f = 'tsconfig.json';
  const s = read(f);
  if (s.includes('"resolveJsonModule"')) { ok(f, 'resolveJsonModule đã có'); }
  else if (CHECK) { miss(f, 'THIẾU "resolveJsonModule": true → import flowable-moddle.json vỡ'); }
  else {
    const a = '"esModuleInterop": true,';
    if (s.includes(a)) {
      write(f, s.replace(a, a + '\n\t\t"resolveJsonModule": true,'));
      fixed(f, 'đã thêm resolveJsonModule');
    } else { miss(f, 'không tìm được điểm chèn (esModuleInterop)'); }
  }
}

// ── 4. biome.json — phạm vi lint ──────────────────────────────────────────
// Chèn bằng REGEX vào mảng `includes` đang có, KHÔNG so khớp cả chuỗi mảng: app khác
// (`projects/dtnn`, `projects/log`) cũng chèn vào đúng mảng này, nên anchor kiểu "chuỗi mảng y
// nguyên bản đối tác" chỉ đúng cho app chạy reapply ĐẦU TIÊN — app sau báo "đối tác đã đổi?" và
// im lặng bỏ qua, 50+ file không được lint.
{
  const f = 'biome.json';
  const s = read(f);
  if (s.includes('projects/notify/**')) { ok(f, 'phạm vi lint đã phủ projects/notify'); }
  else if (CHECK) { miss(f, 'THIẾU "projects/notify/**" → toàn bộ file app này KHÔNG được lint, im lặng'); }
  else {
    const re = /("includes"\s*:\s*\[)([\s\S]*?)(\])/;
    const m = s.match(re);
    if (m) {
      // Mẫu loại trừ phải nằm SAU mẫu bao gồm — Biome áp theo thứ tự, đảo lại thì `!**/*.spec.ts`
      // bị chính `projects/notify/**` phía sau ghi đè và file spec lại được lint.
      const items = m[2].split(',').map((x) => x.trim()).filter(Boolean);
      const negIdx = items.findIndex((x) => x.startsWith('"!'));
      const at = negIdx === -1 ? items.length : negIdx;
      items.splice(at, 0, '"projects/notify/**"');
      items.push('"!projects/notify/**/*.spec.ts"');
      write(f, s.replace(re, `$1${items.join(', ')}$3`));
      fixed(f, 'đã thêm projects/notify vào phạm vi lint');
    } else { miss(f, 'không tìm được mảng "includes" (đối tác đã đổi cấu trúc?)'); }
  }
}

// ── báo cáo ───────────────────────────────────────────────────────────────
const icon = { ok: '  OK   ', fixed: '  SỬA  ', missing: '  THIẾU' };
console.log(CHECK ? 'KIỂM (không sửa gì)\n' : 'TÁI ÁP\n');
for (const x of results) { console.log(`${icon[x.state]} ${x.f.padEnd(16)} ${x.msg}`); }

const bad = results.filter((x) => x.state === 'missing');
if (bad.length) {
  console.log(`\n${bad.length} mục chưa xử lý được — phải sửa tay.`);
  process.exit(1);
}
if (results.some((x) => x.state === 'fixed')) {
  console.log('\nTiếp theo:  pnpm install  &&  pnpm run build:notify  &&  pnpm lint');
}
