# Deploy app DTNN — CI/CD lên 10.15.24.72

Pipeline chỉ chạy khi **`main`/`master`** có thay đổi, và chỉ khi thay đổi đó **ảnh hưởng tới app
này** (xem `.dtnn_rules` trong `.gitlab-ci.yml`). Base code đối tác đổi (`src/**`) → pipeline
**không** chạy, vì app này đã cắt sạch phụ thuộc vào đó.

| | |
|---|---|
| Host | `10.15.24.72` (user `root`) |
| Registry | `10.15.24.72:5000` |
| Image | `dtnn-fe` (tag `<sha>` + `latest`) |
| Container | `dtnn-fe-web` |
| Cổng | **8095** → 80 trong container |
| Network | `dtnn-net` (external, dùng chung với backend) |
| Thư mục trên host | `/opt/dtnn/fe-angular` |
| Runner tag | `ims-runner` |

Truy cập sau khi deploy: **http://10.15.24.72:8095**

## 1. Chuẩn bị MỘT LẦN

### 1a. Biến CI/CD trên GitLab

`Settings > CI/CD > Variables`:

| Biến | Giá trị | Bắt buộc |
|---|---|---|
| `DEPLOY_SSH_PASSWORD` | mật khẩu root của `10.15.24.72` | ✔ — bật **Masked** + **Protected** |
| `DTNN_FE_PORT` | `8095` | tuỳ chọn (mặc định đã là 8095) |

⚠️ **Mật khẩu KHÔNG được ghi vào `.gitlab-ci.yml`** — file đó nằm trong git, ai đọc repo cũng
thấy. Job sẽ dừng ngay với thông báo rõ nếu biến chưa đặt.

### 1b. Trên host `10.15.24.72`

Phần lớn đã có sẵn do backend dùng chung — chỉ cần thêm bước clone:

```bash
# docker, docker compose, registry :5000, network dtnn-net: ĐÃ CÓ (backend đang dùng)
git clone <URL-repo-có-nhúng-deploy-token> /opt/dtnn/fe-angular
```

Nhúng deploy token vào URL remote để CI chỉ `git fetch`, không phải `set-url` mỗi job (token
không bị ghi lại vào `.git/config` theo từng lần chạy) — cùng cách backend đang làm.

Kiểm nhanh điều kiện:

```bash
docker network ls | grep dtnn-net                 # phải có
curl -s http://10.15.24.36:8081 -o /dev/null -w '%{http_code}\n'   # Nexus (@cdtnn-core) phải tới được
docker ps --format '{{.Names}}' | grep api-gateway-api             # gateway để proxy API
ss -ltn | grep :8095                              # phải TRỐNG
```

## 2. Pipeline chạy gì

```
build_dtnn_fe                                  deploy_dtnn_fe
├─ ssh 10.15.24.72                             ├─ docker compose pull
├─ git fetch + checkout <sha>                  ├─ docker compose up -d --force-recreate
├─ node reapply.mjs --check   ← chặn sớm       ├─ đợi HEALTHCHECK -> healthy
├─ docker build -f projects/dtnn/Dockerfile    ├─ GET / phải 200
└─ push <sha> + latest                         └─ thử proxy API (cảnh báo nếu không 200)
```

`reapply.mjs --check` chặn ở đầu build có lý do: nếu ai copy base code mới của đối tác đè lên 4
file cấu hình mà quên chèn lại khai báo, build sẽ hỏng với thông báo khó hiểu ("project dtnn không
tồn tại") hoặc **lint âm thầm bỏ qua 90 file**. Chặn ở đây để lỗi nói đúng nguyên nhân.

Trong Dockerfile: `pnpm lint` chạy **trước** `build:dtnn`. Lint có ERROR là chặn deploy; warning
không chặn (repo đang có 320 warning sẵn từ base code).

## 3. Đã kiểm những gì

Build + chạy container thật trên máy dev trước khi giao:

| | |
|---|---|
| `docker build` | xanh — install 25s · lint 2.8s · build 14s |
| `nginx -t` | `syntax is ok` |
| Container | `status=running health=healthy` |
| Route Angular (`/`, `/category/ap-domain`, `/workflow/process-list`, có query) | 200 + trả `index.html` |
| Asset (`translate/vi.json`, `icons/*`, `favicon`) | 200 |
| i18n | đúng bộ 25 nhóm của dtnn (có `apDomain` + `workflow`) |
| Cache header | `index.html` + `translate/*` no-store · `main-*.js` max-age 1 năm |

**Một lỗi tìm ra nhờ smoke test** (đã sửa): `location /category/` quá rộng — nó nuốt **route
Angular** `/category/ap-domain` và đem đi proxy sang gateway → trang chết (`000`). API thật chỉ ở
`/category/api/`. Nếu không chạy thử container thì lỗi này lên production mới lộ.

## 4. Chưa kiểm được từ máy dev

- **Proxy API qua nginx tới `api-gateway-api:8001`.** Tên container suy từ
  `backend/api-gateway/docker-compose.yml` (`container_name: ${IMAGE_NAME:-api-gateway}-api`) và
  cổng 8001 đã dò thấy mở trên `.72`. Job deploy tự kiểm bước này và **cảnh báo** (không fail) nếu
  không trả 200 — fail thì một sự cố tạm của gateway sẽ chặn deploy.
- **Pipeline thật trên runner `ims-runner`.** Cần đẩy commit lên `main` mới biết.

## 5. Lệnh tay khi cần

```bash
# xem log
ssh root@10.15.24.72 'docker logs -f dtnn-fe-web'

# rollback về commit trước
ssh root@10.15.24.72 'cd /opt/dtnn/fe-angular/projects/dtnn \
  && IMAGE_NAME=dtnn-fe DOCKER_REGISTRY=10.15.24.72:5000 \
     docker compose down \
  && docker tag 10.15.24.72:5000/dtnn-fe:<sha-cũ> 10.15.24.72:5000/dtnn-fe:latest \
  && docker compose up -d'

# xem các tag đang có trong registry
curl -s http://10.15.24.72:5000/v2/dtnn-fe/tags/list

# build tay (từ GỐC repo, không phải từ projects/dtnn)
docker build -f projects/dtnn/Dockerfile -t dtnn-fe:test .
```

## 6. Việc còn treo

**`Dockerfile` ở gốc repo vẫn hỏng.** Nó copy `/app/dist/bundled/browser` nhưng `angular.json`
sinh ra `dist/builded/browser` (`bundled` ≠ `builded`) → `docker build` của **app chính** fail ở
bước COPY. Lỗi có sẵn trong base code đối tác, **không** ảnh hưởng app DTNN (Dockerfile riêng đã
dùng đúng `dist/dtnn/browser`). Cần chốt sửa bên nào nếu muốn deploy cả app chính.

**nginx chưa có HTTPS.** Đang phục vụ HTTP trần trên 8095. Nếu cần TLS thì đặt sau một reverse
proxy chung, đừng thêm chứng thư vào image này.
