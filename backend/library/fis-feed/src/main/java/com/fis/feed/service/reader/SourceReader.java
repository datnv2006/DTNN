package com.fis.feed.service.reader;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.SourceRecord;

import java.util.List;

/** Đọc bản ghi nguồn của MỘT loại nguồn ({@code DOC} / {@code TABLE} / {@code REPORT}) theo lô, sau commit. */
public interface SourceReader {

    String kind();

    /**
     * Đọc theo lô các khoá; khoá không thuộc cấu hình (sai loại chứng từ, không qua bộ lọc, không tồn tại) bị bỏ,
     * KHÔNG trả bản ghi. Tối đa vài trăm khoá mỗi lần gọi (người gọi chia lô).
     */
    List<SourceRecord> read(FeedDefinition def, List<String> keys);

    /** Quét khoá của các bản ghi thuộc cấu hình, tăng dần, lớn hơn {@code after} (null = từ đầu), tối đa {@code limit}. */
    List<String> scanKeys(FeedDefinition def, String after, int limit);
}
