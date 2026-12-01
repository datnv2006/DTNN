package com.fis.notify.service;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fis.cache.helper.RedisHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Đẩy thông báo kênh WEB xuống trình duyệt đang mở, qua SSE.
 *
 * <h2>Vé một lần thay cho Bearer token</h2>
 * <p>{@code EventSource} của trình duyệt KHÔNG gắn được header {@code Authorization} — đó là lý do
 * {@code /inbox/stream} nằm trong whitelist của {@code backend.yml}. Whitelist trần thì ai cũng
 * đọc được thông báo của người khác, nên endpoint tự xác thực bằng <b>vé một lần</b>:
 * FE gọi {@code POST /inbox/stream-ticket} (có Bearer) để lấy vé, rồi mở
 * {@code GET /inbox/stream?ticket=...}.
 *
 * <p>Vé sống trong Redis {@value #TICKET_TTL_SECONDS}s và <b>dùng một lần</b>: {@link #consumeTicket}
 * chỉ trả về username nếu {@code del} của CHÍNH nó thành công. Hai client cùng dùng một vé thì
 * đúng một client thắng — không cần lệnh {@code GETDEL} (fis-cache chưa bọc lệnh đó).
 *
 * <h2>Nhiều tab, nhiều pod</h2>
 * <p>Một người có thể mở nhiều tab -&gt; {@code Set<SseEmitter>} cho mỗi username.
 *
 * <p>⚠️ <b>Registry này nằm TRONG BỘ NHỚ của một pod.</b> Chạy nhiều bản notify-service thì lượt
 * đẩy chỉ tới các tab đang nối vào ĐÚNG pod xử lý thông báo đó; tab nối pod khác không nhận được
 * gì. Hiện DEV chỉ 1 bản nên chưa lộ. Muốn nhiều bản thì phải chuyển sang Redis pub/sub
 * ({@code cache.redis.pubsub.enabled} đã bật, {@link RedisHelper#publish} đã có) — chưa làm, và
 * đây là điều kiện phải xử lý TRƯỚC khi scale, không phải sau.
 *
 * <p>Mất kết nối là chuyện thường (đóng tab, mạng rớt, proxy cắt). Người nhận không mất thông báo:
 * mọi thông báo WEB đã nằm ở {@code notify_send_log}, FE tra lại qua {@code POST /inbox/search}.
 * SSE chỉ để hiện ngay, KHÔNG phải kênh vận chuyển tin cậy.
 *
 * @since 2026-09-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InboxStreamService {

    private static final long TICKET_TTL_SECONDS = 30L;
    private static final String TICKET_PREFIX = "notify:sse:ticket:";

    /** Giữ kết nối qua proxy hay cắt idle. Nhỏ hơn timeout mặc định 60s của nginx. */
    public static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(20);

    /** SSE timeout. {@code 0} = không hết hạn; đặt hữu hạn để pod không giữ mãi kết nối chết. */
    private static final long EMITTER_TIMEOUT_MS = Duration.ofHours(2).toMillis();

    /**
     * Số kết nối tối đa cho MỖI người. Nhiều tab là chuyện thường, hàng nghìn thì không.
     *
     * <p>Không có hạn thì một vòng lặp nối lại của FE dồn được hàng nghìn emitter sống, mỗi cái
     * giữ một kết nối HTTP trong 2 giờ — hết luồng của servlet container trước khi hết heap.
     */
    private static final int MAX_CONNECTIONS_PER_USER = 5;

    private final RedisHelper redis;

    /**
     * Khoá = {@code appCode|username} (14/10/2026: hộp thư theo ỨNG DỤNG). Một người mở cả web 8095 lẫn web
     * khác thì mỗi web chỉ nhận thông báo thuộc phân hệ của nó.
     */
    private final Map<String, Set<SseEmitter>> emitters = new ConcurrentHashMap<>();

    /** Người dùng + app WEB của một vé / một kết nối. */
    public record Subscriber(String appCode, String username) {

        String key() {
            return appCode + '|' + username;
        }

        /** appCode không chứa {@code |} (luật mã app) nên tách ở dấu đầu tiên là đúng. */
        static Subscriber parse(String value) {
            int i = value.indexOf('|');
            return i <= 0 ? null : new Subscriber(value.substring(0, i), value.substring(i + 1));
        }
    }

    // region Vé

    /** Sinh vé một lần cho {@code username} trên app WEB {@code appCode}. */
    public String issueTicket(String appCode, String username) {
        String ticket = UUID.randomUUID().toString().replace("-", "");
        redis.set(TICKET_PREFIX + ticket, new Subscriber(appCode, username).key(), Duration.ofSeconds(TICKET_TTL_SECONDS));
        return ticket;
    }

    /**
     * Đổi vé lấy người dùng + app, đồng thời tiêu vé.
     *
     * @return {@code null} nếu vé không tồn tại, đã hết hạn, hoặc đã bị client khác tiêu
     */
    public Subscriber consumeTicket(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        String key = TICKET_PREFIX + ticket;
        String value = redis.get(key, String.class).orElse(null);
        if (value == null) {
            return null;
        }
        // `del` là chốt: chỉ ai xoá được mới là người dùng vé. Đọc rồi mới xoá nên có khe hở
        // vài micro-giây giữa hai lệnh, nhưng khe đó không cho phép DÙNG vé hai lần.
        // Vé cấp trước bản 14/10 (chỉ username, không có app) parse ra null -> 401, FE lấy vé mới.
        return redis.del(key) ? Subscriber.parse(value) : null;
    }

    // endregion

    // region Kết nối

    /** Mở một kết nối SSE cho một người trên một app WEB. */
    public SseEmitter subscribe(Subscriber subscriber) {
        String username = subscriber.key();
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        // compute (không phải computeIfAbsent + add rời): thao tác trên map phải nguyên tử với
        // remove(), không thì remove() cuối cùng có thể gỡ bỏ chính Set vừa nhận emitter mới —
        // tab đó không nhận được gì cho tới khi nginx cắt.
        emitters.compute(username, (k, existing) -> {
            Set<SseEmitter> set = existing != null ? existing : new CopyOnWriteArraySet<>();
            // Cắt bớt khi vượt hạn: mỗi tab là một kết nối giữ 2 giờ. Vòng lặp nối lại của FE
            // (hoặc người dùng cố ý) sẽ dồn hàng nghìn emitter sống -> hết luồng và hết heap.
            // Bỏ CÁI CŨ NHẤT, giữ cái vừa mở: người dùng đang xem tab mới.
            while (set.size() >= MAX_CONNECTIONS_PER_USER) {
                SseEmitter oldest = set.iterator().next();
                set.remove(oldest);
                oldest.complete();
                log.info("Đóng kết nối SSE cũ nhất của {} — vượt hạn {} kết nối/người",
                        username, MAX_CONNECTIONS_PER_USER);
            }
            set.add(emitter);
            return set;
        });
        Set<SseEmitter> set = emitters.getOrDefault(username, Set.of());

        emitter.onCompletion(() -> remove(username, emitter));
        emitter.onTimeout(() -> remove(username, emitter));
        emitter.onError(e -> remove(username, emitter));

        try {
            // Gửi ngay 1 event để FE biết đã nối được, và để proxy flush response header.
            emitter.send(SseEmitter.event().name("connected")
                    .data(Map.of("username", subscriber.username(), "appCode", subscriber.appCode())));
        } catch (IOException ex) {
            remove(username, emitter);
            log.debug("Client {} đóng kết nối ngay khi vừa mở: {}", username, ex.getMessage());
        }
        log.debug("SSE mở cho {} — hiện có {} kết nối", username, set.size());
        return emitter;
    }

    /** Đẩy một thông báo tới mọi tab đang mở của {@code username} TRÊN app {@code appCode}. Không có thì bỏ qua. */
    public void push(String appCode, String recipient, Object payload) {
        String username = new Subscriber(appCode, recipient).key();
        Set<SseEmitter> set = emitters.get(username);
        if (set == null || set.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : set) {
            try {
                emitter.send(SseEmitter.event().name("notification").data(payload));
            } catch (IOException | IllegalStateException ex) {
                // Kết nối đã chết mà callback chưa kịp chạy. Không log ERROR: đây là chuyện
                // thường, và thông báo vẫn nằm ở notify_send_log nên không mất.
                remove(username, emitter);
                log.debug("Bỏ một kết nối SSE chết của {}: {}", username, ex.getMessage());
            }
        }
    }

    /** Nhịp giữ kết nối — comment SSE, FE không thấy như một event. */
    public void heartbeat() {
        emitters.forEach((username, set) -> {
            for (SseEmitter emitter : set) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (IOException | IllegalStateException ex) {
                    remove(username, emitter);
                }
            }
        });
    }

    /** Số kết nối đang mở — cho actuator/chẩn đoán. */
    public int connectionCount() {
        return emitters.values().stream().mapToInt(Set::size).sum();
    }

    /**
     * Gỡ một emitter, dọn khoá rỗng.
     *
     * <p>Cả hai bước trong MỘT lần {@code compute}: bản trước làm rời ({@code set.remove} rồi
     * {@code emitters.remove(username, set)}) và có khe hở — nếu emitter cuối bị gỡ đúng lúc một
     * {@code subscribe} vừa thêm emitter mới vào CÙNG Set đó thì {@code remove} theo giá trị vẫn
     * khớp (cùng tham chiếu) và gỡ luôn Set đang giữ một kết nối sống.
     *
     * <p>Dọn khoá rỗng là bắt buộc: không dọn thì map phình theo số username đã TỪNG kết nối.
     */
    private void remove(String username, SseEmitter emitter) {
        emitters.compute(username, (k, set) -> {
            if (set == null) {
                return null;
            }
            set.remove(emitter);
            return set.isEmpty() ? null : set;
        });
    }

    // endregion
}
