package com.fis.logging.processor.mongo;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;

import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Đặt index TTL cho một collection Mongo: chưa có thì tạo, có rồi mà khác thời hạn thì
 * {@code collMod} về giá trị mới.
 *
 * <h2>3 điều BẮT BUỘC phải biết trước khi sửa file này</h2>
 * <ol>
 *   <li><b>TTL chỉ chạy trên index MỘT FIELD.</b> Gắn {@code expireAfterSeconds} vào compound
 *       index thì MongoDB <b>bỏ qua im lặng</b> — index vẫn tạo được, vẫn dùng để query được,
 *       nhưng không xoá gì cả. Nên collection nào cần TTL đều phải có thêm index đơn trên field
 *       thời gian, dù field đó đã là tiền tố của một compound index khác.</li>
 *   <li><b>Đổi thời hạn KHÔNG được bằng {@code createIndex}.</b> Index đã tồn tại với
 *       {@code expireAfterSeconds} khác sẽ làm {@code createIndex} lỗi
 *       {@code IndexOptionsConflict} (code 85). Phải {@code collMod} — xem {@link #modifyTtl}.</li>
 *   <li><b>Xoá KHÔNG tức thì.</b> Tiến trình nền của MongoDB quét mỗi 60 giây, và với collection
 *       lớn thì lần dọn đầu tiên chạy khá lâu. Bật cờ rồi thấy số document chưa giảm ngay là
 *       bình thường.</li>
 * </ol>
 *
 * <h2>Vì sao KHÔNG phải {@code @Component}</h2>
 * <p>Là lớp thường, nơi dùng tự {@code new}. Nếu khai bean thì mọi service đều tạo nó (module này
 * được component-scan khắp nơi qua {@code ComponentScanConfig}) và đều phải phân giải
 * {@code MongoTemplate} — thêm một mối phụ thuộc cho service không ghi Mongo, chẳng để làm gì.
 *
 * <h2>Vì sao nằm ở fis-logging-processor</h2>
 * <p>Không phải chỗ đẹp nhất, nhưng là chỗ khả thi nhất: helper cần Mongo trên compile classpath,
 * mà {@code fis-common}/{@code fis-data} đều không có Mongo — thêm vào đó là kéo Mongo vào MỌI
 * service. Hai module đang ghi Mongo là {@code fis-logging-processor} và {@code fis-audit}; chọn
 * cái thứ nhất. Chuyển chỗ khi nào có module Mongo dùng chung thật.
 *
 * @author system
 * @since 2026-09-10
 */
@Slf4j
@RequiredArgsConstructor
public class MongoTtlIndexHelper {

    /** Trả về từ {@link #currentTtlSeconds} khi index có nhưng KHÔNG phải index TTL. */
    private static final long NOT_A_TTL_INDEX = -1L;

    private final MongoTemplate mongoTemplate;

    /**
     * Bảo đảm {@code collection} có index TTL tên {@code indexName} trên {@code field} với thời
     * hạn {@code ttl}.
     *
     * <p>Mọi lỗi chỉ ghi log, KHÔNG ném lên: đây là việc dọn dẹp, không phải điều kiện để service
     * chạy được. Nhưng log ở mức ERROR và nói rõ hệ quả, để không ai đọc log rồi tưởng đã có TTL.
     *
     * @return {@code true} nếu sau khi chạy collection chắc chắn có index TTL đúng thời hạn
     */
    public boolean ensureTtlIndex(String collection, String field, String indexName, Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            log.error("Thời hạn lưu của {} không hợp lệ ({}) — collection này sẽ KHÔNG được dọn", collection, ttl);
            return false;
        }
        long seconds = ttl.toSeconds();
        try {
            Long current = currentTtlSeconds(collection, indexName);
            if (current == null) {
                createTtl(collection, field, indexName, seconds);
                log.info("Đã tạo index TTL {} trên {}.{} — giữ {} ngày", indexName, collection, field, ttl.toDays());
                return true;
            }
            if (current == NOT_A_TTL_INDEX) {
                // Trùng tên nhưng không phải index TTL: collMod sẽ lỗi, mà đổi tên index thì lần
                // sau lại tạo thêm cái nữa. Để người xử lý, không tự xoá index của ai đó.
                log.error("Index {} trên {} đã tồn tại nhưng KHÔNG phải index TTL — cần xoá tay rồi khởi động lại",
                        indexName, collection);
                return false;
            }
            if (current == seconds) {
                log.info("Index TTL {} đã đúng thời hạn {} ngày, không đổi gì", indexName, ttl.toDays());
                return true;
            }
            modifyTtl(collection, indexName, seconds);
            log.info("Đã đổi thời hạn index TTL {}: {}s -> {}s ({} ngày)", indexName, current, seconds, ttl.toDays());
            return true;
        } catch (RuntimeException ex) {
            log.error("Không đặt được TTL cho {} — collection này sẽ KHÔNG tự dọn. Lý do: {}",
                    collection, ex.getMessage(), ex);
            return false;
        }
    }

    /**
     * {@code null} = chưa có index tên đó. {@link #NOT_A_TTL_INDEX} = có index nhưng thiếu
     * {@code expireAfterSeconds}.
     */
    private Long currentTtlSeconds(String collection, String indexName) {
        for (Document idx : mongoTemplate.getCollection(collection).listIndexes()) {
            if (indexName.equals(idx.getString("name"))) {
                Object expire = idx.get("expireAfterSeconds");
                return expire instanceof Number n ? n.longValue() : NOT_A_TTL_INDEX;
            }
        }
        return null;
    }

    private void createTtl(String collection, String field, String indexName, long seconds) {
        IndexOptions options = new IndexOptions()
                .name(indexName)
                .expireAfter(seconds, TimeUnit.SECONDS)
                // Không khoá collection khi tạo index trên collection đang được ghi liên tục.
                .background(true);
        mongoTemplate.getCollection(collection).createIndex(Indexes.ascending(field), options);
    }

    /**
     * {@code collMod} là cách DUY NHẤT đổi {@code expireAfterSeconds} của index đã tồn tại.
     *
     * <p>Xoá rồi tạo lại cũng được, nhưng trên collection lớn đó là một khoảng thời gian không có
     * index — đúng lúc đó mọi query của màn tra cứu sẽ quét toàn bộ.
     */
    private void modifyTtl(String collection, String indexName, long seconds) {
        Document command = new Document("collMod", collection)
                .append("index", new Document("name", indexName).append("expireAfterSeconds", seconds));
        mongoTemplate.getDb().runCommand(command);
    }
}
