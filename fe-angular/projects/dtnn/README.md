# projects/dtnn — chức năng nghiệp vụ DTNN

App Angular **độc lập**. Không đọc một dòng nào trong `src/` (base code do đối tác cung cấp), nên
đối tác gửi bản base mới thì copy đè `src/` **không ảnh hưởng gì tới app này** — không phải rà.

| | |
|---|---|
| Màn hình | Danh mục dùng chung (`/category/ap-domain`) · Thiết kế quy trình BPMN (`/workflow/process-list`) |
| Backend | `category-service` qua gateway, prefix `/category/api` |
| Chạy dev | `pnpm run start:dtnn` → http://localhost:4400 |
| Build | `pnpm run build:dtnn` → `dist/dtnn/browser` |

## Quy trình khi đối tác gửi base code mới

```bash
# 1. copy base mới đè lên src/, public/, và các file cấu hình gốc
# 2. tái áp khai báo của app này vào 4 file cấu hình
node projects/dtnn/reapply.mjs
# 3. xác nhận
pnpm install && pnpm run build:dtnn && pnpm lint
```

Hết. Không có bước nào phải đọc diff của đối tác.

`reapply.mjs --check` chỉ kiểm không sửa — dùng cho CI. Script idempotent, chạy lại không nhân bản.

### 4 file phải tái áp và vì sao

Đây là **toàn bộ** phần còn phải làm tay. Chúng là file cấp workspace, đối tác cũng gửi.

| File | Khai gì | Thiếu thì |
|---|---|---|
| `angular.json` | block project `"dtnn"` (93 dòng) | `ng build dtnn` báo project không tồn tại |
| `package.json` | 4 dep bpmn + `@types/file-saver` + 2 script | build vỡ "module not found" |
| `tsconfig.json` | `"resolveJsonModule": true` | import `flowable-moddle.json` vỡ |
| `biome.json` | `"projects/dtnn/**"` trong `files.includes` | ⚠ **im lặng** — 90 file không được lint |

3 cái đầu hỏng ồn ào, biết ngay. Chỉ `biome.json` là im lặng — nên `reapply.mjs` kiểm cả 4.

## Cấu trúc

```
projects/dtnn/
├── reapply.mjs                 tái áp 4 file cấu hình (xem trên)
├── scripts/                    KHÔNG có trên git (.gitignore) — công cụ chạy tay của DEV
│   ├── _closure.py             tính đóng gói bắc cầu: dtnn còn phụ thuộc src/ chỗ nào
│   ├── _vendor.py              copy đóng gói đó vào đây, ghi banner xuất xứ
│   ├── _check-isolation.py     đọc sourcemap bundle -> chứng minh 0 file đối tác
│   └── e2e-menu-navigation.py  bấm menu thật, bắt lỗi menu không điều hướng
├── tailwind.config.js          content phủ CHỈ projects/dtnn/** (không còn cần src/**)
├── tsconfig.app.json           paths khai LẠI, trỏ bản copy trong project này
├── proxy.dtnn.json             dev: gateway 10.15.24.72:8001
├── proxy.local.json            test với category-service chạy cục bộ
├── public/
│   ├── translate/{vi,en}.json  từ điển i18n riêng (25 nhóm)
│   ├── icons/ · images/        copy từ base code
│   └── favicon.ico
└── src/
    ├── styles.scss             + 4 CSS engine bpmn-js
    ├── scss/                   [VENDORED] tailwind + primeng-reset + variables
    ├── environments/           [VENDORED]
    └── app/
        ├── app.routes.ts · app.config.ts · app.component.*
        ├── core/
        │   ├── api.dtnn.const.ts     endpoint apDomain + wfDraft (CỦA MÌNH)
        │   └── (còn lại)             [VENDORED]
        ├── components/menu-panel/    menu-panel.util.ts [VENDORED] + kiểu MenuItemPanel
        ├── layout/
        │   ├── dtnn-layout.component.*   khung màn (CỦA MÌNH)
        │   └── dtnn-menu.const.ts        menu (CỦA MÌNH)
        ├── utils/                    [VENDORED]
        ├── types/                    khai báo bpmn-js
        └── features/                 category · workflow (52 file, CỦA MÌNH)
```

## Code copy từ đối tác — 29 file / 821 dòng

Mỗi file có banner đầu dòng ghi **đường dẫn gốc + commit + ngày copy**:

```ts
// [VENDORED tu base code doi tac] src/app/app-interceptor.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/app-interceptor.ts
```

Nhóm chính: `AppInterceptor` (153) · `TokenService` (126) · `cookie-impl` (87) ·
`MenuPanelUtil` · `UiService` + `LocaleService` (82) ·
`CustomHttpLoader` (39) · `api.const` (33) · `exception-handler` (31) · `AppHttpApiService` (13) ·
`StoreBase` + `FacadeRegistry` (10) · `scss/*` (74) · còn lại nhỏ.

**Alias không phải sửa.** `tsconfig.app.json` khai lại `paths` trỏ vào bản copy, nên 52 file feature
giữ nguyên `@core/...`, `@components/...` mà vẫn ăn code trong project này.

### ⚠️ Cái giá của việc copy

**Hạ tầng auth bị đóng băng.** `AppInterceptor` + `TokenService` + `cookie-impl` = 366 dòng xử lý
refresh token, session hết hạn, relay Authorization. Đối tác sửa lỗi ở đó — kể cả lỗi bảo mật —
app này **không nhận được**.

Muốn đối chiếu thì dùng lệnh trong banner. Ví dụ xem đối tác đã đổi gì kể từ lúc copy:

```bash
git diff 2bf9f1e -- src/app/app-interceptor.ts src/app/core/services/token.service.ts
```

Nên soát định kỳ, hoặc ít nhất mỗi lần đối tác nói có sửa phần đăng nhập.

**Không cách ly khỏi npm.** 4 package `@cdtnn-core/*` vẫn dùng chung với app chính (code này dùng
16 symbol của `@cdtnn-core/ui`). Lockfile ghim version nên `pnpm install` không tự nhảy; chỉ đổi khi
ai đó chạy `pnpm up "@cdtnn-core/*" --latest`. Đã cân nhắc ghim cứng version và **quyết định không**
— đó là component library có version, tương thích ngược, và vỡ thì vỡ ở compile.

## Kiểm tính độc lập

> ⚠️ Các script `.py` dưới đây **không nằm trong repo** — xem `.gitignore`. Clone máy mới sẽ
> không có chúng; xin trực tiếp người viết. CI không gọi tới nên thiếu cũng không vỡ build.

```bash
pnpm exec ng build dtnn --configuration development     # cần sourcemap
python projects/dtnn/scripts/_check-isolation.py
```

Đọc sourcemap của bundle rồi liệt kê mọi file nguồn đã biên dịch vào. Phải in
`0 file cua doi tac trong bundle`. Hiện: 84 file nguồn, tất cả thuộc `projects/dtnn`.

Nếu vô tình thêm import trỏ ra `src/`, chạy `python projects/dtnn/scripts/_closure.py` để biết
phải copy thêm gì.

## Deploy

App này deploy RIÊNG, có CI/CD riêng — **xem [DEPLOY.md](DEPLOY.md)**.

| | |
|---|---|
| Trigger | push `main`/`master` **và** có thay đổi ảnh hưởng app này |
| Đích | `10.15.24.72:8095` · container `dtnn-fe-web` · network `dtnn-net` |
| File | `.gitlab-ci.yml` (gốc repo) · `Dockerfile` · `nginx.conf` · `docker-compose.yml` (thư mục này) |

`pnpm run build:prd` **không** build project này — dùng `pnpm run build:dtnn`.

⚠️ `Dockerfile` ở **gốc repo** (của app chính) copy `dist/bundled/browser` nhưng build sinh ra
`dist/builded/browser` — lỗi gõ có sẵn trong base code, chưa sửa. Không ảnh hưởng app DTNN vì
`projects/dtnn/Dockerfile` dùng đúng `dist/dtnn/browser`.

## Ngôn ngữ

Đặt **tất định**: đọc `localStorage['locale']`, mặc định `vi`, fallback `en`.

App chính có 2 chỗ tranh nhau (`AppComponent` gọi `use('en')`, `LocaleService` gọi
`use(localStorage || 'vi')`) nên UI lúc ra tiếng Việt lúc tiếng Anh giữa các lần tải trang — đã
quan sát được khi chạy E2E. Không lặp lại ở đây.

## Test

E2E Playwright 27 kịch bản, chạy thật qua `ng serve dtnn` → `category-service` → Oracle + MinIO.
Ảnh + kết quả: `plans/reports/wf-e2e-dtnn/`.

```bash
# 1. backend
cd CodeDEV/backend && ./gradlew :category-service:bootRun  
# 2. frontend trỏ backend cục bộ
pnpm exec ng serve dtnn --port 4400 --proxy-config projects/dtnn/proxy.local.json
```
