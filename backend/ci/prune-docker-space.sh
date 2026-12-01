#!/bin/sh
# Dọn dung lượng Docker trên HOST deploy, có giới hạn rõ ràng.
#
#   Tham số: $1 = tiền tố registry (DOCKER_REGISTRY, vd 10.15.24.72:5000)
#            $2 = số tag-theo-commit giữ lại cho MỖI repo (mặc định 3)
#            $3 = tuổi tối thiểu của build cache bị xoá, dạng của --filter until (mặc định 72h)
#            $4 = 1 = XOÁ THẬT tag cũ; 0 (mặc định) = chỉ BÁO xem sẽ xoá gì
#
# HAI CHẾ ĐỘ, có chủ đích:
#   - Mặc định ($4=0): chỉ dọn build cache + image dangling. Cả hai KHÔNG phải đích rollback của
#     ai, xoá đi chỉ làm lần build sau chậm hơn. Phần tag cũ thì chỉ IN RA sẽ xoá gì.
#   - $4=1: xoá thật tag cũ. Đây là bỏ đích rollback, nên phải có người bấm — job CI gọi nó ở
#     chế độ này là `when: manual`.
#
# VÌ SAO CẦN — SẬP THẬT 2026-09-10:
# đĩa `/` của 10.15.24.72 đầy 100% (107G/107G, còn 20K). MỌI job deploy fail cùng lúc với các
# thông báo KHÁC NHAU và không cái nào nói "hết đĩa":
#   - build_log_service    : "received unexpected HTTP status: 500 Internal Server Error" (push registry)
#   - build_notify_service : "Unable to create '.git/index.lock': No space left on device"
#   - deploy_api_gateway   : "mkdir /u01/docker/overlay2/...-init: no space left on device"
# Trước đó vài giờ, 5 container của một stack khác trên cùng host đã bị kill (Exited 137).
#
# HAI THỨ TÍCH TỤ, KHÔNG CÁI NÀO ĐƯỢC DỌN:
#   1. Build cache — đo được 24.59GB, 0 active. Job build sinh ra, không ai xoá.
#   2. Tag image theo commit — 18.07GB, 60 tag trên 17 repo. Mỗi pipeline sinh ~13 image × ~600MB.
#      `docker image prune -f` trong .deploy_template KHÔNG dọn được: nó chỉ xoá image DANGLING,
#      mà image có tag `<repo>:<sha>` thì không dangling. Đo lúc đĩa đầy: dangling = 0.
#
# 4 LUẬT AN TOÀN (đây là host DÙNG CHUNG, có stack của nhóm khác):
#   1. CHỈ chạm repo có tiền tố registry của mình. Không bao giờ chạm `mongo`, `mysql`,
#      `elasticsearch`, `kibana`, `file-convert-service`, hay image nào của ai đó.
#   2. CHỈ xoá tag khớp ĐÚNG 40 ký tự hex (commit sha) — đó là artifact của pipeline.
#      Tag `latest` KHÔNG BAO GIỜ bị xoá (đã đo: 19 tag `latest` trên host, không cái nào khớp).
#   3. Giữ lại N tag mới nhất mỗi repo, làm đích rollback.
#   4. KHÔNG dùng `docker rmi -f`. Image đang được container nào dùng thì Docker tự từ chối, và
#      đó là kết quả ĐÚNG — `-f` sẽ gỡ tag khỏi image đang chạy, sau đó không ai biết container
#      đang chạy bằng code nào.
set -u

REGISTRY="${1:?thieu tham so DOCKER_REGISTRY}"
KEEP="${2:-3}"
CACHE_AGE="${3:-72h}"
PRUNE_TAGS="${4:-0}"

echo "=== Dung luong TRUOC ==="
df -h / | tail -1
docker system df 2>/dev/null || true
echo

# ---------------------------------------------------------------------------------------------
# 1. Build cache — an toan nhat: khong ai tham chieu. Giu cache moi (< CACHE_AGE) de khong mat
#    het loi ich cache cua cac lan build lien tiep.
# ---------------------------------------------------------------------------------------------
echo "=== Build cache cu hon $CACHE_AGE ==="
docker builder prune -f --filter "until=$CACHE_AGE" 2>&1 | tail -3
echo

# ---------------------------------------------------------------------------------------------
# 2. Image dangling. .deploy_template cung goi lenh nay, nhung no goi NGAY SAU khi keo image cua
#    RIENG service do; day la sau khi moi service deploy xong.
# ---------------------------------------------------------------------------------------------
echo "=== Image dangling ==="
docker image prune -f 2>&1 | tail -2
echo

# ---------------------------------------------------------------------------------------------
# 3. Tag theo commit cu. Xem 4 luat an toan o dau file.
# ---------------------------------------------------------------------------------------------
if [ "$PRUNE_TAGS" = 1 ]; then
    echo "=== Tag theo commit cu — XOA THAT (giu $KEEP moi nhat / repo) ==="
else
    echo "=== Tag theo commit cu — CHI BAO, khong xoa (giu $KEEP moi nhat / repo) ==="
    echo "    Muon xoa that: chay job prune_docker_tags (when: manual)."
fi

repos=$(docker images --format '{{.Repository}}' 2>/dev/null \
        | grep "^${REGISTRY}/" \
        | sort -u)

if [ -z "$repos" ]; then
    echo "  Khong co repo nao co tien to $REGISTRY — khong lam gi"
else
    for repo in $repos; do
        # --format kem CreatedAt de sap theo thoi gian; `docker images` KHONG bao dam thu tu.
        # `grep -E '^[0-9a-f]{40}$'` la cho `latest` va moi tag khac bi loai.
        tags=$(docker images --format '{{.CreatedAt}}|{{.Tag}}' "$repo" 2>/dev/null \
               | sort -r \
               | cut -d'|' -f2 \
               | grep -E '^[0-9a-f]{40}$' || true)

        [ -z "$tags" ] && continue

        total=$(echo "$tags" | wc -l | tr -d ' ')
        if [ "$total" -le "$KEEP" ]; then
            echo "  $repo: $total tag, <= $KEEP -> giu nguyen"
            continue
        fi

        old=$(echo "$tags" | tail -n +$((KEEP + 1)))
        n=$(echo "$old" | wc -l | tr -d ' ')

        if [ "$PRUNE_TAGS" != 1 ]; then
            echo "  $repo: $total tag -> se xoa $n cu nhat"
            continue
        fi

        echo "  $repo: $total tag -> xoa $n cu nhat"
        for t in $old; do
            docker rmi "$repo:$t" >/dev/null 2>&1 \
                || echo "      giu $t (dang duoc dung hoac co phu thuoc)"
        done
    done
fi

echo
echo "=== Dung luong SAU ==="
df -h / | tail -1

# Con dung >= 85% thi bao ON AO: het thu de don o muc nay, phai co nguoi xu ly.
used_pct=$(df --output=pcent / 2>/dev/null | tail -1 | tr -dc '0-9')
if [ -n "$used_pct" ] && [ "$used_pct" -ge 85 ]; then
    echo
    echo "CANH BAO: dia con dung $used_pct% SAU KHI da don."
    if [ "$PRUNE_TAGS" != 1 ]; then
        echo "Buoc tiep: chay job prune_docker_tags (when: manual) de xoa tag theo commit cu."
    else
        echo "Da don het thu script nay duoc phep don. Can nguoi xu ly: mo rong volume, hoac ra"
        echo "soat image/volume cua cac stack khac tren cung host (file-convert-service,"
        echo "elasticsearch, kibana, mysql...)."
    fi
    exit 1
fi
