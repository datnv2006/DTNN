package com.fis.feed.service;

import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.service.reader.SourceReader;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cửa vào đọc nguồn: chọn {@link SourceReader} theo {@code SOURCE_KIND}. */
@Component
public class FeedRecordReader {

    private final Map<String, SourceReader> readers = new HashMap<>();

    public FeedRecordReader(List<SourceReader> all) {
        all.forEach(r -> readers.put(r.kind(), r));
    }

    public List<SourceRecord> read(FeedDefinition def, List<String> keys) {
        return reader(def).read(def, keys);
    }

    public List<String> scanKeys(FeedDefinition def, String after, int limit) {
        return reader(def).scanKeys(def, after, limit);
    }

    private SourceReader reader(FeedDefinition def) {
        SourceReader r = readers.get(def.sourceKind());
        if (r == null) {
            throw new FeedConfigException("feedConfig.validation.sourceKind.invalid", def.sourceKind());
        }
        return r;
    }
}
