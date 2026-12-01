# Dockerfile RIÊNG cho app DTNN (projects/dtnn).
#
# Chạy từ GỐC repo, không phải từ thư mục này — build context cần cả package.json, pnpm-lock.yaml,
# angular.json, tsconfig, và src/ (workspace Angular cần đủ để resolve):
#   docker build -f projects/dtnn/Dockerfile -t <image> .
#
# KHÁC Dockerfile ở gốc repo (của app chính, do đối tác gửi) ở 3 điểm:
#   1. build `build:dtnn` -> dist/dtnn/browser  (Dockerfile gốc lấy dist/bundled/browser, mà
#      angular.json sinh ra dist/builded/browser — lỗi gõ có sẵn, chưa sửa; ở đây không dính).
#   2. nginx.conf riêng CÓ proxy API. Bản gốc không proxy gì, mà environment.prd.ts đặt
#      apiUrl:'' nên browser gọi same-origin -> thiếu proxy là mọi lời gọi API 404.
#   3. Chạy `pnpm lint` TRƯỚC khi build (giống bản gốc). Biome lint 122 file mất ~1.5s nên không
#      đáng để tách ra job riêng — mà tách thì lại cần node trên host .72 hoặc thêm giả thiết về
#      mạng của runner.

FROM node:22-bookworm-slim AS builder

WORKDIR /app

# corepack có sẵn trong image node:22 -> không cần `npm i -g pnpm`
RUN corepack enable && corepack prepare pnpm@11.22.0 --activate

# .npmrc mang registry nội bộ cho scope @cdtnn-core (Nexus 10.15.24.36:8081).
# pnpm-workspace.yaml mang `minimumReleaseAge: 0` — thiếu nó thì pnpm 11 CHẶN install khi
# @cdtnn-core/* mới publish trong 24h, và job CI hỏng với ERR_PNPM_MINIMUM_RELEASE_AGE_VIOLATION.
COPY package.json pnpm-lock.yaml .npmrc pnpm-workspace.yaml ./

# --frozen-lockfile: dựng đúng version trong lockfile. Lockfile lệch package.json thì FAIL ngay
# ở đây thay vì âm thầm cài bản khác rồi deploy ra sản phẩm không khớp bản đã test.
RUN pnpm install --frozen-lockfile

COPY . .

# Lint chặn deploy nếu có ERROR (biome exit != 0). Warning không chặn — repo đang có 320 warning
# sẵn từ base code, coi chúng là lỗi thì không deploy được gì.
RUN pnpm lint

RUN pnpm run build:dtnn

# ---- Runtime ----
FROM nginx:alpine

RUN addgroup -g 1001 -S webuser && \
    adduser -u 1001 -S webuser -G webuser

# Root sở hữu file tĩnh + cấu hình (không để user không-root ghi đè); nginx chỉ cần quyền đọc.
COPY --from=builder /app/dist/dtnn/browser /usr/share/nginx/html
COPY ./projects/dtnn/nginx.conf /etc/nginx/nginx.conf

RUN mkdir -p /var/cache/nginx /var/log/nginx && \
    chown -R webuser:webuser /var/cache/nginx /var/log/nginx && \
    chmod -R 755 /var/cache/nginx /var/log/nginx && \
    chmod -R a+rX,go-w /usr/share/nginx/html && \
    chmod 644 /etc/nginx/nginx.conf

# HEALTHCHECK để job deploy biết container đã sống thật, không chỉ "running".
# Thiếu nó thì CI phải đoán bằng cách chờ 30s (xem .deploy_template ở backend).
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=3 \
    CMD wget -qO /dev/null http://127.0.0.1/ || exit 1

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
