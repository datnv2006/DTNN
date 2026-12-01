#!/bin/sh
# Phát hiện service bị BỎ DEPLOY — code đã vào main mà container vẫn chạy bản cũ.
#
# Chạy TRÊN HOST deploy (10.15.24.72), trong thư mục clone của repo.
#   Tham số: $1 = commit hiện tại của pipeline (CI_COMMIT_SHA)
#
# BẪY ĐÃ SẬP THẬT 2 LẦN, cả 2 đều IM LẶNG và pipeline vẫn xanh:
#
#   1. notify-service: commit 06e51ef (08/09 13:54) thêm POST /notify-template/preview + siết
#      SSTI cho FreeMarker. Job deploy fail vì cổng chờ 150s mà service boot 158.7s. Không ai
#      chạy lại. Sang 09/09 container vẫn là image build lúc 11:59 -> POST /preview trả 405 và
#      lớp chống SSTI KHÔNG chạy, trong khi main đã có code cả ngày.
#
#   2. log-service: MR TTL merge thành f30f783, pipeline 595821 bị `auto_cancel` huỷ vì có push
#      f4db723 ngay sau. Pipeline của f4db723 lọc job theo `changes:` CỦA CHÍNH NÓ — mà nó không
#      chạm log-service, nên log-service không được ai build lại. Index TTL không bao giờ được
#      tạo; phải vào Mongo đếm index mới biết.
#
# Đây là lỗ HỆ THỐNG của cách ghép `workflow.auto_cancel` + `rules: changes:`, không phải sự cố
# lẻ: 2 merge sát nhau là service của merge trước rơi khỏi MỌI pipeline.
#
# Script này KHÔNG tự sửa. Việc của nó là biến lỗi im lặng thành lỗi ồn ào.
#
# VÌ SAO LÀ FILE RIÊNG, KHÔNG NHỒI VÀO .gitlab-ci.yml:
# đoạn này phải chạy qua `ssh "..."` nên mọi thứ nằm trong một chuỗi nháy kép — `$(...)`,
# backtick, và `\` cuối dòng đều bị lớp ngoài ăn mất một tầng. Đã viết sai đúng cái đó một lần:
# `\\$(cat ...)` chạy command substitution trên RUNNER thay vì trên host, và `\` cuối dòng bị
# gộp thành dấu cách. Tách ra file thì shell chỉ còn một tầng, đọc được và test được.
set -eu

HEAD_SHA="${1:?thieu tham so CI_COMMIT_SHA}"

# Danh sách module PHẢI khớp phần `include:` của .gitlab-ci.yml.
# Thêm service mới mà quên thêm vào đây thì service đó không bao giờ được kiểm.
MODULES="api-gateway category-service config-engine-service
         inventory-service report-service bpm-service log-service notify-service
         jobrunr-service"

# Phạm vi ảnh hưởng của MỘT service = thư mục module + code dùng chung.
# Jar nhúng code library/ + common/ lúc build, nên sửa 2 chỗ đó mà không rebuild thì container
# chạy code cũ trong khi CI vẫn xanh. Giống danh sách `changes:` ở <service>.gitlab-ci.yml.
SHARED="common library build.gradle.kts settings.gradle.kts libs.versions.toml lombok.config gradle gradlew"

# Đường dẫn CÓ trong jar nhưng runtime KHÔNG đọc -> đổi mà không deploy lại thì cũng không sai gì.
#
# Hiện chỉ có script SQL chạy tay (`src/main/resources/db/*.sql` — seed/DDL, xem header từng file:
# repo không có Flyway/Liquibase). Chúng được đóng vào jar nhưng không ai đọc từ đó.
#
# VÌ SAO PHẢI LOẠI: 2026-09-10 job này FAIL chỉ vì `notify-service/src/main/resources/db/ntf-seed.sql`
# đổi. Đúng về mặt "artifact khác main", nhưng hàm ý "service đang chạy bản THIẾU CODE" thì sai.
# Cùng ngày nó bắt đúng một ca thật (log-service thiếu 3 file library) — và chính vì thế phải giữ
# nó SẠCH: báo sai vài lần là người ta học cách bỏ qua, rồi lần thật sẽ trôi luôn.
#
# ⚠️ CHỈ loại `db/`. `src/main/resources/*.yml` và `messages/*.properties` PHẢI giữ — đổi cấu hình
# mà không deploy lại là đúng nghĩa service đang chạy sai.
#
# ⚠️ Lọc bằng `grep -v` SAU `git diff`, KHÔNG dùng pathspec `:(exclude)...`: host là CentOS 7, git
# 1.8.x chưa hiểu magic `:(exclude)` (có từ 1.9) ⇒ `git diff` lỗi, mà bản cũ nuốt lỗi bằng
# `2>/dev/null | head` ⇒ ra rỗng ⇒ báo "OK" cho service đang chạy bản cũ. Dính thật 28/10:
# bpm/log/notify thiếu 5 file library/fis-logging + backend.yml mà job vẫn xanh.
EXCLUDE_REGEX='/src/main/resources/db/'

git fetch --all --prune >/dev/null 2>&1 || true

drift=0
for m in $MODULES; do
    sha_file="$m/.deployed-sha"

    if [ ! -f "$sha_file" ]; then
        echo "  ?   $m: chua co .deployed-sha (binh thuong o lan chay dau sau khi them co che nay)"
        continue
    fi

    deployed=$(cat "$sha_file")

    if [ "$deployed" = "$HEAD_SHA" ]; then
        echo "  OK  $m: dang chay dung $HEAD_SHA"
        continue
    fi

    # Commit đã deploy có thể không còn tồn tại (nhánh bị xoá + gc). Không coi đó là drift,
    # nhưng phải nói ra: không so được thì không kết luận được.
    if ! git cat-file -e "${deployed}^{commit}" 2>/dev/null; then
        echo "  ?   $m: khong tim thay commit da deploy ($deployed) trong repo — khong so duoc"
        continue
    fi

    # `git diff` lỗi (vd git cũ, repo hỏng) ⇒ KHÔNG kết luận "OK": không so được thì phải ồn ào.
    if ! all=$(git diff --name-only "$deployed" "$HEAD_SHA" -- "$m" $SHARED 2>&1); then
        echo "  !!  $m: KHONG SO DUOC ($deployed..$HEAD_SHA) — git diff loi:"
        echo "$all" | sed 's/^/          /'
        drift=1
        continue
    fi
    changed=$(printf '%s\n' "$all" | grep -v -e "$EXCLUDE_REGEX" -e '^$' | head -20 || true)

    if [ -z "$changed" ]; then
        echo "  OK  $m: dang o $deployed nhung khong co thay doi nao anh huong -> dung la khong can deploy"
    else
        echo "  !!  $m: DANG CHAY BAN CU $deployed, thieu thay doi cua:"
        echo "$changed" | sed 's/^/          /'
        drift=1
    fi
done

if [ "$drift" = 1 ]; then
    echo
    echo "CO SERVICE DANG CHAY BAN CU (hoac khong so duoc — xem dong !! o tren)."
    echo "Cach xu ly: vao Pipelines > pipeline nay > Retry dung job build_<service> va"
    echo "deploy_<service> cua service bi bao, hoac day mot commit cham vao module do."
    exit 1
fi

echo "Khong co service nao bi bo deploy."
