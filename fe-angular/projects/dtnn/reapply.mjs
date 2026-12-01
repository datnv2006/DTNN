#!/usr/bin/env node
/**
 * Tái áp khai báo của app DTNN vào 4 file cấu hình do đối tác gửi.
 *
 * DÙNG KHI NÀO: sau mỗi lần copy base code mới của đối tác đè lên repo.
 * Bản mới của họ không có phần khai của app này, nên `ng build dtnn` sẽ báo project không tồn tại.
 *
 *   node projects/dtnn/reapply.mjs            # chèn lại + báo cáo
 *   node projects/dtnn/reapply.mjs --check    # chỉ kiểm, không sửa (dùng cho CI)
 *
 * Idempotent: chạy nhiều lần không nhân bản. Không chạm bất cứ thứ gì khác trong 4 file đó.
 *
 * VÌ SAO CẦN: `projects/dtnn/**` đã độc lập hoàn toàn (0 file đối tác trong bundle — kiểm bằng
 * `node projects/dtnn/../../_check-isolation.py`). Nhưng 4 file dưới đây là cấp workspace, đối
 * tác cũng gửi, nên copy đè là mất khai báo. Đây là toàn bộ phần còn phải làm tay.
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '..', '..');
const CHECK = process.argv.includes('--check');
const r = (f) => path.join(ROOT, f);
const read = (f) => fs.readFileSync(r(f), 'utf8');
const write = (f, s) => fs.writeFileSync(r(f), s, 'utf8');
const byKey = ([a], [b]) => (a < b ? -1 : Number(a > b));

const results = [];
const ok = (f, msg) => results.push({ f, state: 'ok', msg });
const fixed = (f, msg) => results.push({ f, state: 'fixed', msg });
const miss = (f, msg) => results.push({ f, state: 'missing', msg });

// ── 1. angular.json — block project "dtnn" ────────────────────────────────
const DTNN_PROJECT = {
  projectType: 'application',
  schematics: {
    '@schematics/angular:component': {
      style: 'scss', standalone: true, prefix: 'dtnn', changeDetection: 'OnPush',
    },
  },
  root: 'projects/dtnn',
  sourceRoot: 'projects/dtnn/src',
  prefix: 'dtnn',
  architect: {
    build: {
      builder: '@angular-devkit/build-angular:application',
      options: {
        outputPath: 'dist/dtnn',
        index: 'projects/dtnn/src/index.html',
        browser: 'projects/dtnn/src/main.ts',
        polyfills: ['zone.js'],
        tsConfig: 'projects/dtnn/tsconfig.app.json',
        inlineStyleLanguage: 'scss',
        stylePreprocessorOptions: { includePaths: ['projects/dtnn/src/scss/shared'] },
        assets: [
          { glob: '**/*', input: 'projects/dtnn/public' },
          // pdf.js (màn Ký số SIM): worker + cmaps/font chuẩn/wasm/icc phục vụ offline cùng origin.
          { glob: 'pdf.worker.min.mjs', input: 'node_modules/pdfjs-dist/build', output: '/assets/pdfjs' },
          { glob: '**/*', input: 'node_modules/pdfjs-dist/cmaps', output: '/assets/pdfjs/cmaps' },
          { glob: '**/*', input: 'node_modules/pdfjs-dist/standard_fonts', output: '/assets/pdfjs/standard_fonts' },
          { glob: '**/*', input: 'node_modules/pdfjs-dist/wasm', output: '/assets/pdfjs/wasm' },
          { glob: '**/*', input: 'node_modules/pdfjs-dist/iccs', output: '/assets/pdfjs/iccs' },
        ],
        styles: ['projects/dtnn/src/styles.scss', 'primeicons/primeicons.css'],
        scripts: [],
      },
      configurations: {
        production: {
          budgets: [
            { type: 'initial', maximumWarning: '1MB', maximumError: '5MB' },
            { type: 'anyComponentStyle', maximumWarning: '1MB', maximumError: '2MB' },
          ],
          fileReplacements: [{
            replace: 'projects/dtnn/src/environments/environment.ts',
            with: 'projects/dtnn/src/environments/environment.prd.ts',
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
        production: { buildTarget: 'dtnn:build:production' },
        development: { buildTarget: 'dtnn:build:development', proxyConfig: 'projects/dtnn/proxy.dtnn.json' },
      },
      defaultConfiguration: 'development',
    },
    'extract-i18n': { builder: '@angular-devkit/build-angular:extract-i18n' },
    test: {
      builder: '@angular-devkit/build-angular:karma',
      options: {
        polyfills: ['zone.js', 'zone.js/testing'],
        tsConfig: 'projects/dtnn/tsconfig.spec.json',
        inlineStyleLanguage: 'scss',
        stylePreprocessorOptions: { includePaths: ['projects/dtnn/src/scss/shared'] },
        assets: [
          { glob: '**/*', input: 'projects/dtnn/public' },
          { glob: 'pdf.worker.min.mjs', input: 'node_modules/pdfjs-dist/build', output: '/assets/pdfjs' },
        ],
        styles: ['projects/dtnn/src/styles.scss'],
        scripts: [],
      },
    },
  },
};

{
  const f = 'angular.json';
  const j = JSON.parse(read(f));
  if (j.projects?.dtnn) {
    ok(f, 'block "dtnn" đã có');
  } else if (CHECK) {
    miss(f, 'THIẾU block project "dtnn" → ng build dtnn sẽ báo project không tồn tại');
  } else {
    // Chèn dạng TEXT, không round-trip cả file: angular.json gốc lẫn tab với 2-space,
    // round-trip sẽ chuẩn hoá toàn bộ và tạo diff 200+ dòng trên file của đối tác.
    let s = read(f);
    // git checkout / copy từ Windows có thể trả về CRLF. Dò xuống dòng thực tế rồi mới ghép —
    // hardcode '\n' là anchor không khớp và script âm thầm bỏ qua (đã dính khi tự test).
    const NL = s.includes('\r\n') ? '\r\n' : '\n';
    const block = JSON.stringify({ dtnn: DTNN_PROJECT }, null, 2)
      .replace(/^\{\n/, '').replace(/\n\}$/, '')
      .split('\n').map((l) => '  ' + l).join(NL);
    // Điểm chèn = dấu đóng của "projects" ngay trước "cli". Thụt lề gốc lẫn tab với 2-space.
    const re = new RegExp(String.raw`(${NL}(?:\t|  )\},${NL}(?:\t|  )"cli")`);
    const m = s.match(re);
    if (m) {
      s = s.replace(re, `,${NL}${block}$1`);
      JSON.parse(s);                       // chặn ghi ra file JSON hỏng
      write(f, s);
      fixed(f, 'đã chèn block project "dtnn"');
    } else { miss(f, 'không tìm được điểm chèn (kết thúc "projects" trước "cli")'); }
  }
}

// ── 2. package.json — 4 dep bpmn + 2 script ───────────────────────────────
{
  const f = 'package.json';
  const j = JSON.parse(read(f));
  const dep = {
    '@bpmn-io/properties-panel': '3.44.1',
    'bpmn-js': '18.19.0',
    'bpmn-js-properties-panel': '5.59.0',
    'file-saver': '2.0.5',
    'pdfjs-dist': '6.3.289',
  };
  const dev = { '@types/file-saver': '2.0.7' };
  const scripts = {
    'start:dtnn': 'ng serve dtnn --port 4400',
    'build:dtnn': 'ng build dtnn --configuration production',
  };
  const lacking = [
    ...Object.keys(dep).filter((k) => !j.dependencies?.[k]),
    ...Object.keys(dev).filter((k) => !j.devDependencies?.[k]),
    ...Object.keys(scripts).filter((k) => !j.scripts?.[k]),
  ];
  if (!lacking.length) { ok(f, '4 dep bpmn + 2 script đã có'); }
  else if (CHECK) { miss(f, `THIẾU: ${lacking.join(', ')} → build vỡ "module not found"`); }
  else {
    Object.assign(j.dependencies, dep);
    Object.assign(j.devDependencies, dev);
    Object.assign(j.scripts, scripts);
    j.dependencies = Object.fromEntries(Object.entries(j.dependencies).sort(byKey));
    j.devDependencies = Object.fromEntries(Object.entries(j.devDependencies).sort(byKey));
    write(f, JSON.stringify(j, null, '\t') + '\n');
    fixed(f, `đã thêm: ${lacking.join(', ')} — CHẠY LẠI pnpm install`);
  }
}

// ── 3. tsconfig.json — resolveJsonModule ──────────────────────────────────
// KHÔNG cần alias @layout/* nữa: projects/dtnn/tsconfig.app.json tự khai paths trỏ bản copy.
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
{
  const f = 'biome.json';
  const s = read(f);
  if (s.includes('projects/dtnn/**')) { ok(f, 'phạm vi lint đã phủ projects/dtnn'); }
  else if (CHECK) { miss(f, 'THIẾU "projects/dtnn/**" → 52 file KHÔNG được lint, im lặng'); }
  else {
    const a = '"includes": ["src/app/**", "!src/app/**/*.spec.ts"],';
    if (s.includes(a)) {
      write(f, s.replace(a,
        '"includes": ["src/app/**", "projects/dtnn/**", "!src/app/**/*.spec.ts", "!projects/dtnn/**/*.spec.ts"],'));
      fixed(f, 'đã thêm projects/dtnn vào phạm vi lint');
    } else { miss(f, 'không tìm được mảng includes (đối tác đã đổi?)'); }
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
  console.log('\nTiếp theo:  pnpm install  &&  pnpm run build:dtnn  &&  pnpm lint');
}
