#!/bin/sh
# Phát hiện app FE bị BỎ DEPLOY — code đã vào main mà container vẫn chạy bundle cũ.
#
# Chạy TRÊN HOST deploy (10.15.24.72), trong thư mục clone của repo này.
#   Tham số: $1 = commit hiện tại của pipeline (CI_COMMIT_SHA)
#
# ─── ĐÃ SẬP THẬT 2026-09-10, IM LẶNG HOÀN TOÀN ───────────────────────────────────────────
# MR !28 (màn tra log gửi thông báo, app `notify`) merge vào main. Pipeline 596316 của đúng
# commit đó FAIL ở `build_notify_fe` với `No space left on device` (đĩa host đầy 100%), nên
# `deploy_notify_fe` bị `skipped`.
#
# Sau đó KHÔNG pipeline nào build lại `notify-fe`: các commit tiếp theo không chạm
# `projects/notify` nên `rules: changes:` không khớp. Màn hình đã merge nằm đó HÀNG GIỜ mà
# không lên DEV, và KHÔNG CÓ GÌ báo ra — pipeline mới nhất vẫn xanh.
#
# Cách duy nhất phát hiện được lúc đó: grep chuỗi API trong bundle của container đang chạy.
# Không ai làm việc đó theo thói quen. Script này thay việc đó.
#
# Đây là lỗ HỆ THỐNG của cách ghép `workflow.auto_cancel` + `rules: changes:`, giống hệt lỗ mà
# `CodeDEV/backend/ci/check-deploy-drift.sh` được viết ra để bắt (ở đó đã sập 2 lần). Repo này
# dùng CÙNG khuôn CI nhưng trước giờ KHÔNG có cơ chế tương ứng.
#
# Script này KHÔNG tự sửa. Việc của nó là biến lỗi im lặng thành lỗi ồn ào.
#
# ─── VÌ SAO LÀ FILE RIÊNG, KHÔNG NHỒI VÀO .gitlab-ci.yml ─────────────────────────────────
# Đoạn này chạy qua `remote "..."` nên mọi thứ nằm trong một chuỗi nháy kép — `$(...)`, backtick
# và `\` cuối dòng đều bị lớp ngoài ăn mất một tầng. Bên backend đã viết sai đúng chỗ đó một lần.
set -eu

HEAD_SHA="${1:?thieu tham so CI_COMMIT_SHA}"

# "<ten-app>:<thu-muc>" — tên app dùng để in ra và khớp tên job build_/deploy_.
# Thêm app FE mới mà quên thêm vào đây thì app đó KHÔNG BAO GIỜ được kiểm.
APPS="log:projects/log notify:projects/notify dtnn:projects/dtnn"

# Phạm vi ảnh hưởng CHUNG. Phải khớp phần `changes:` của `.log_rules`/`.notify_rules`/`.dtnn_rules`
# — TRỪ `.gitlab-ci.yml`, xem ghi chú ngay dưới.
#
# CỐ Ý KHÔNG bắt `src/**`: 3 app đã cắt sạch phụ thuộc vào base code đối tác, `changes:` cũng
# không bắt. Base code đối tác đổi thì không app nào cần build lại.
SHARED="package.json pnpm-lock.yaml pnpm-workspace.yaml angular.json tsconfig.json biome.json .npmrc"

# ⚠️ `.gitlab-ci.yml` CÓ trong `changes:` nhưng CỐ Ý KHÔNG có ở đây. Hai câu hỏi khác nhau:
#     `changes:`  -> "có cần BUILD LẠI không"      -> có, đổi CI thì nên build lại
#     drift       -> "image đang chạy có THIẾU CODE không" -> không, CI không nằm trong bundle
# Đưa nó vào đây là mỗi lần sửa CI đều báo cả 3 app drift. Cảnh báo sai vài lần là người ta học
# cách bỏ qua, rồi lần thật sẽ trôi luôn — bên backend đã trả giá đúng chuyện này (MR !39, job
# fail chỉ vì một file .sql chạy tay).
#
# Cùng lý do, loại luôn thư mục tài liệu/script chạy tay nếu về sau có thêm.
EXCLUDE_PATHSPEC=':(exclude)*/docs/*'

git fetch --all --prune >/dev/null 2>&1 || true

drift=0
for item in $APPS; do
    app="${item%%:*}"
    dir="${item##*:}"
    sha_file="$dir/.deployed-sha"

    if [ ! -f "$sha_file" ]; then
        echo "  ?   $app: chua co .deployed-sha (binh thuong o lan chay dau sau khi them co che nay)"
        continue
    fi

    deployed=$(cat "$sha_file")

    if [ "$deployed" = "$HEAD_SHA" ]; then
        echo "  OK  $app: dang chay dung $HEAD_SHA"
        continue
    fi

    # Commit đã deploy có thể không còn tồn tại (nhánh bị xoá + gc). Không coi đó là drift, nhưng
    # phải nói ra: không so được thì không kết luận được.
    if ! git cat-file -e "${deployed}^{commit}" 2>/dev/null; then
        echo "  ?   $app: khong tim thay commit da deploy ($deployed) trong repo — khong so duoc"
        continue
    fi

    changed=$(git diff --name-only "$deployed" "$HEAD_SHA" -- "$dir" $SHARED "$EXCLUDE_PATHSPEC" 2>/dev/null | head -20)

    if [ -z "$changed" ]; then
        echo "  OK  $app: dang o $deployed nhung khong co thay doi nao anh huong -> dung la khong can deploy"
    else
        echo "  !!  $app: DANG CHAY BAN CU $deployed, thieu thay doi cua:"
        echo "$changed" | sed 's/^/          /'
        drift=1
    fi
done

if [ "$drift" = 1 ]; then
    echo
    echo "CO APP FE DANG CHAY BAN CU."
    echo "Cach xu ly: vao Pipelines > pipeline cua commit da merge > Retry dung job build_<app>_fe"
    echo "va deploy_<app>_fe, hoac day mot commit cham vao projects/<app>."
    echo
    echo "Kiem cheo nhanh (chuoi bat ky chi co o code moi):"
    echo "  docker exec <app>-fe-web grep -rl '<chuoi-can-tim>' /usr/share/nginx/html/"
    exit 1
fi

echo "Khong co app FE nao bi bo deploy."
