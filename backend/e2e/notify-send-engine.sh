#!/bin/sh
# E2E engine gửi thông báo — mức L1 (API + DB) theo skill `es:test-e2e`.
#
#   sh e2e/notify-send-engine.sh [--keep]
#
# CHẠY TỪ MÁY CÓ: curl, python3, ssh tới DEPLOY_HOST (khoá hoặc sshpass).
#
# ĐI QUA TOÀN BỘ NGĂN XẾP THẬT, không mock gì:
#   POST gateway -> common.NotificationServiceImpl -> Kafka `dtnn.notify.outbound-event`
#   -> notify-service OutboundNotifyKafkaListener -> tra NTF_TEMPLATE (Oracle) -> render FreeMarker
#   -> 4 bộ gửi -> ghi `notify_send_log` (Mongo)
# Assert đọc thẳng Mongo, KHÔNG qua API `/notify-send-log/search` — API đó cần Bearer mà luồng
# CI không có token (xem §GIỚI HẠN).
#
# ─── LUẬT AN TOÀN (bắt buộc của es:test-e2e) ───────────────────────────────────────────────
# Mọi dữ liệu test mang prefix `E2E_` ở correlationId. Cleanup CHỈ xoá document có prefix đó.
# KHÔNG bao giờ xoá theo thời gian hay theo eventCode — làm vậy là cuốn theo dữ liệu thật.
#
# ─── GIỚI HẠN — ĐỌC TRƯỚC KHI TIN KẾT QUẢ ─────────────────────────────────────────────────
# 1. KHÔNG phủ tầng UI (mức L2). App notify cần token Keycloak qua SSO (cần trình duyệt), và
#    basic-auth không dùng được vì biến `BUSINESS_BASIC_PASSWORD` KHÔNG tồn tại trong CI/CD.
#    Nên "màn tra log hiển thị đúng" CHƯA được test tự động — phải có người mở màn.
# 2. Producer dùng `/category/api/notification/send` vì service đó CHƯA bật
#    require-authentication. Chính đó là phần nợ bảo mật đang chờ chốt; ngày nó được siết thì
#    script này phải đổi sang gọi có token.
# 3. Kênh EMAIL/SMS/MOBILE trên DEV KHÔNG gửi được thật (thiếu MAIL_GRAPH_CLIENT_SECRET,
#    endpoint SMS là dữ liệu giả, chưa có FCM). Script assert đúng các trạng thái THẤT BẠI đó —
#    đó là hành vi đúng của engine, KHÔNG phải test bị hỏng. Khi credential có thật thì ca
#    EMAIL/SMS phải đổi kỳ vọng.
set -u

GATEWAY="${GATEWAY:-http://10.15.24.72:8001}"
DEPLOY_HOST="${DEPLOY_HOST:-10.15.24.72}"
DEPLOY_USER="${DEPLOY_USER:-root}"
MONGO_CONTAINER="${MONGO_CONTAINER:-dtnn-mongodb}"
MONGO_DB="${MONGO_DB:-admin_log}"
INFRA_COMPOSE="${INFRA_COMPOSE:-/opt/dtnn-infra/docker-compose.yml}"

# Bộ khoá template có thật trong db/ntf-seed.sql. Đổi seed thì đổi ở đây.
ORG="DEFAULT"
MODULE="IMPORT"
EVENT="IMPORT_APPROVED"

PREFIX="E2E_$(date +%s)"
KEEP=0
[ "${1:-}" = "--keep" ] && KEEP=1

pass=0
fail=0

say()  { printf '%s\n' "$*"; }
ok()   { pass=$((pass + 1)); printf '  PASS  %s\n' "$*"; }
bad()  { fail=$((fail + 1)); printf '  FAIL  %s\n' "$*"; }

remote() {
    ssh -o BatchMode=yes -o StrictHostKeyChecking=no -o ConnectTimeout=20 \
        "$DEPLOY_USER@$DEPLOY_HOST" "$1"
}

# Chạy file JS trong mongosh. Lấy credential từ compose của hạ tầng — KHÔNG hardcode mật khẩu.
mongo_js() {
    remote "
        U=\$(grep -o 'MONGO_INITDB_ROOT_USERNAME: .*' $INFRA_COMPOSE | head -1 | sed 's/.*: //')
        P=\$(grep -o 'MONGO_INITDB_ROOT_PASSWORD: .*' $INFRA_COMPOSE | head -1 | sed 's/.*: //')
        cat > /tmp/e2e.js && docker cp /tmp/e2e.js $MONGO_CONTAINER:/tmp/e2e.js >/dev/null &&
        docker exec $MONGO_CONTAINER mongosh --quiet -u \"\$U\" -p \"\$P\" --authenticationDatabase admin /tmp/e2e.js
    "
}

# publish <ten-ca> <json-body-khong-co-correlationId>
publish() {
    _name="$1"
    _body="$2"
    _corr="${PREFIX}_${_name}"
    _full=$(printf '%s' "$_body" | python3 -c "
import json,sys
d = json.load(sys.stdin)
d['correlationId'] = '$_corr'
d.setdefault('extra', {}).update({'orgUnitCode': '$ORG', 'moduleCode': '$MODULE'})
print(json.dumps(d, ensure_ascii=False))
")
    _code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 25 \
        -X POST "$GATEWAY/category/api/notification/send" \
        -H 'Content-Type: application/json' -d "$_full")
    if [ "$_code" = 204 ] || [ "$_code" = 200 ]; then
        return 0
    fi
    bad "$_name: publish tra HTTP $_code (mong 204/200)"
    return 1
}

say "=== E2E engine gui thong bao — muc L1 (API + DB) ==="
say "gateway   : $GATEWAY"
say "prefix    : $PREFIX   (cleanup chi xoa document co prefix nay)"
say "bo khoa   : $ORG / $MODULE / $EVENT"
say ""

# ─── PHẦN 1: bảo mật (không cần chờ engine) ───────────────────────────────────────────────
say "--- 1. Bao mat: endpoint nghiep vu phai 401 khong token ---"
for ep in notify-template/search notify-send-log/search inbox/search inbox/unread-count; do
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 \
        -X POST "$GATEWAY/notify/api/$ep" -H 'Content-Type: application/json' -d '{}')
    [ "$code" = 401 ] && ok "$ep -> 401" || bad "$ep -> $code (mong 401)"
done
# Whitelist phai VAN mo, khong thi bat require-authentication da chan ca healthcheck.
for ep in actuator/health v3/api-docs; do
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 "$GATEWAY/notify/api/$ep")
    [ "$code" = 200 ] && ok "$ep -> 200 (whitelist)" || bad "$ep -> $code (mong 200)"
done
# SSE: ve rac phai 401. Bo phan kiem ve di la ai cung doc duoc thong bao nguoi khac.
code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 "$GATEWAY/notify/api/inbox/stream?ticket=E2E_ve_rac")
[ "$code" = 401 ] && ok "inbox/stream ve rac -> 401" || bad "inbox/stream ve rac -> $code (mong 401)"
say ""

# ─── PHẦN 2: phát sự kiện ─────────────────────────────────────────────────────────────────
say "--- 2. Phat 5 su kien (REST -> Kafka) ---"
publish web '{"eventCode":"'"$EVENT"'","channelCodes":["WEB"],"recipients":["E2E_user"],"recipientType":"USERNAME","variables":{"docNo":"E2E_PNK","warehouseName":"E2E_Kho","receiverName":"E2E_Nguoi","docDate":"01/01/2026"}}' \
    && ok "publish web"
publish mail_noaddr '{"eventCode":"'"$EVENT"'","channelCodes":["EMAIL"],"recipients":["E2E_user"],"recipientType":"USERNAME","variables":{"docNo":"E2E_PNK","warehouseName":"E2E_Kho","receiverName":"E2E_Nguoi","docDate":"01/01/2026"}}' \
    && ok "publish mail_noaddr"
publish sms_failed '{"eventCode":"'"$EVENT"'","channelCodes":["SMS"],"recipients":["0900000000"],"recipientType":"PHONE","variables":{"docNo":"E2E_PNK","docDate":"01/01/2026"}}' \
    && ok "publish sms_failed"
publish notpl '{"eventCode":"E2E_SU_KIEN_KHONG_TON_TAI","channelCodes":["WEB"],"recipients":["E2E_user"],"recipientType":"USERNAME"}' \
    && ok "publish notpl"
publish xss '{"eventCode":"'"$EVENT"'","channelCodes":["EMAIL"],"recipients":["E2E_user"],"recipientType":"USERNAME","variables":{"docNo":"E2E_PNK","warehouseName":"E2E_Kho","docDate":"01/01/2026","receiverName":"<script>alert(1)</script>"}}' \
    && ok "publish xss"
publish fanout '{"eventCode":"'"$EVENT"'","recipients":["E2E_user"],"recipientType":"USERNAME","variables":{"docNo":"E2E_FANOUT","warehouseName":"E2E_Kho","receiverName":"E2E_Nguoi","docDate":"01/01/2026"}}' \
    && ok "publish fanout (khong khai channelCodes)"
say ""

# ─── PHẦN 3: chờ engine rồi assert trên Mongo ─────────────────────────────────────────────
# Chờ THEO ĐIỀU KIỆN, không sleep cố định: engine chạy bất đồng bộ qua Rabbit nên thời gian
# không xác định, mà sleep cứng thì hoặc chậm hoặc đỏ ngẫu nhiên.
say "--- 3. Cho engine xu ly (toi da 60s) ---"
got=0
i=0
while [ "$i" -lt 20 ]; do
    i=$((i + 1))
    got=$(printf "print(db.getSiblingDB('%s').notify_send_log.countDocuments({correlationId:{\$regex:'^%s'}}));" "$MONGO_DB" "$PREFIX" | mongo_js 2>/dev/null | tr -dc '0-9')
    [ -n "$got" ] && [ "$got" -ge 8 ] && break
    sleep 3
done
say "  so dong da ghi: ${got:-0} (mong >= 8: web1 + mail1 + sms1 + notpl1 + xss1 + fanout3)"
say ""

say "--- 4. Assert tung ca ---"
# Ket qua tung assert do mongosh in ra dang "PASS <mo ta>" / "FAIL <mo ta>" roi shell dem lai.
ASSERT_OUT=$(cat <<JS | mongo_js 2>/dev/null
const c = db.getSiblingDB('$MONGO_DB').notify_send_log;
const P = '$PREFIX';
const rows = c.find({ correlationId: { \$regex: '^' + P } }).toArray();
const by = (suffix, ch) => rows.find(r => r.correlationId === P + '_' + suffix && (!ch || r.channelCode === ch));

function check(cond, msg) { print((cond ? 'PASS  ' : 'FAIL  ') + msg); }

const web = by('web', 'WEB');
check(!!web && web.status === 'SENT', 'WEB -> SENT');
check(!!web && web.renderedBody && web.renderedBody.indexOf('E2E_PNK') >= 0,
      'WEB body co thay bien \${docNo} (render that su chay)');
check(!!web && web.attemptCount === 1, 'WEB attemptCount = 1');
check(!!web && !!web.requestId, 'WEB co requestId (MDC do listener dat)');
check(!!web && web.contentType === 'TEXT', 'WEB contentType = TEXT');

const mail = by('mail_noaddr', 'EMAIL');
check(!!mail && mail.status === 'NO_ADDRESS', 'EMAIL + recipientType=USERNAME -> NO_ADDRESS');
check(!!mail && (mail.errorMessage || '').indexOf('recipientType=EMAIL') >= 0,
      'EMAIL errorMessage noi ro phai truyen recipientType=EMAIL');
check(!!mail && !!mail.renderedTitle,
      'EMAIL da render TRUOC khi kiem dia chi (render truoc, gui sau)');

const sms = by('sms_failed', 'SMS');
check(!!sms && sms.status === 'FAILED', 'SMS endpoint gia -> FAILED');
check(!!sms && (sms.errorMessage || '').indexOf('FAKE_FPT_SMS') >= 0,
      'SMS errorMessage co ten endpoint');
check(!!sms && (sms.attemptCount === null || sms.attemptCount === undefined),
      'SMS attemptCount = null (khong biet: retry o tang fis-integration)');

const notpl = by('notpl', 'WEB');
check(!!notpl && notpl.status === 'NO_TEMPLATE', 'su kien la -> NO_TEMPLATE');
const nm = (notpl && notpl.errorMessage) || '';
check(nm.indexOf('$ORG') >= 0 && nm.indexOf('$MODULE') >= 0 && nm.indexOf('WEB') >= 0,
      'NO_TEMPLATE errorMessage co du 4 truc');

const xss = by('xss', 'EMAIL');
const xb = (xss && xss.renderedBody) || '';
check(xb.indexOf('<script>') < 0, 'template HTML: KHONG con <script> nguyen van');
check(xb.indexOf('&lt;script&gt;') >= 0, 'template HTML: da escape thanh &lt;script&gt;');
check(xb.indexOf('<p>') >= 0, 'template HTML: markup CUA TEMPLATE khong bi escape');

const fan = rows.filter(r => r.correlationId === P + '_fanout');
const fanCh = fan.map(r => r.channelCode).sort();
check(fan.length >= 3, 'fan-out: khong khai channelCodes -> ' + fan.length + ' dong (mong >= 3)');
check(fanCh.indexOf('WEB') >= 0 && fanCh.indexOf('EMAIL') >= 0 && fanCh.indexOf('SMS') >= 0,
      'fan-out phu EMAIL+SMS+WEB, thuc te: [' + fanCh.join(',') + ']');

// Khong dong nao duoc thieu 2 field dinh danh — thieu la khong tra cuu duoc o man log.
check(rows.every(r => !!r.eventCode && !!r.createdAt), 'moi dong co eventCode + createdAt');

// TTL index: phai la index DON field, 90 ngay.
const ttl = c.getIndexes().find(i => i.name === 'ix_send_ttl_created');
check(!!ttl, 'ton tai index ix_send_ttl_created');
check(!!ttl && ttl.expireAfterSeconds === 7776000, 'TTL = 7776000s (90 ngay)');
check(!!ttl && Object.keys(ttl.key).length === 1, 'TTL nam tren index DON field (Mongo bo qua TTL tren compound)');
JS
)
printf '%s\n' "$ASSERT_OUT" | while IFS= read -r line; do
    case "$line" in
        PASS*) printf '  %s\n' "$line" ;;
        FAIL*) printf '  %s\n' "$line" ;;
    esac
done
apass=$(printf '%s\n' "$ASSERT_OUT" | grep -c '^PASS' || true)
afail=$(printf '%s\n' "$ASSERT_OUT" | grep -c '^FAIL' || true)
pass=$((pass + apass))
fail=$((fail + afail))
say ""

# ─── PHẦN 4: cleanup ──────────────────────────────────────────────────────────────────────
if [ "$KEEP" = 1 ]; then
    say "--- 5. Giu du lieu test (--keep). Xoa tay: correlationId bat dau '$PREFIX' ---"
else
    say "--- 5. Cleanup (chi xoa document co prefix $PREFIX) ---"
    del=$(printf "print(db.getSiblingDB('%s').notify_send_log.deleteMany({correlationId:{\$regex:'^%s'}}).deletedCount);" "$MONGO_DB" "$PREFIX" | mongo_js 2>/dev/null | tr -dc '0-9')
    say "  da xoa ${del:-0} document"
fi
say ""

say "=== KET QUA: $pass PASS / $fail FAIL ==="
say ""
say "KHONG PHU (xem §GIOI HAN dau file):"
say "  - Tang UI (muc L2): can token Keycloak qua SSO -> phai co nguoi mo man xac nhan"
say "  - Gui THAT email/SMS/push: thieu MAIL_GRAPH_CLIENT_SECRET, endpoint SMS la du lieu gia,"
say "    chua co FCM. Script assert dung cac trang thai THAT BAI do."
[ "$fail" -eq 0 ] || exit 1
