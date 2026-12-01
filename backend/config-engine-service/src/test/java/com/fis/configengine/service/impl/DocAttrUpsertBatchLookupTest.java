package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocContentRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P6: {@code upsertAttrs} đọc DOC_ATTR hiện có của chứng từ bằng MỘT câu thay vì một câu / trường; kết quả ghi như cũ
 * (thêm khoá mới, sửa khoá đổi giá trị, bỏ qua khoá không đổi); khoá có &gt; 1 dòng vẫn tra riêng như trước.
 */
class DocAttrUpsertBatchLookupTest {

    private static final long DOC_ID = 9L;

    private final DocAttrRepository repo = mock(DocAttrRepository.class);
    private final DocAttrServiceImpl service = new DocAttrServiceImpl(repo,
            new DocContentServiceImpl(mock(DocContentRepository.class), mock(DocFieldKeyRepository.class)));

    private static DocAttr row(String key, String value) {
        return DocAttr.builder().docHeaderId(DOC_ID).fieldKey(key).value(value).build();
    }

    @Test
    void oneLookupForAllKeysThenInsertUpdateOrSkipAsBefore() {
        DocAttr same = row("A", "1");
        DocAttr changed = row("B", "old");
        when(repo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(same, changed));
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("A", "1");
        attrs.put("B", "new");
        attrs.put("C", "x");

        service.upsertAttrs(DOC_ID, attrs);

        verify(repo, never()).findByDocHeaderIdAndFieldKey(anyLong(), anyString());
        verify(repo, never()).save(same);
        verify(repo).save(changed);
        assertEquals("new", changed.getValue());
        verify(repo, times(2)).save(any(DocAttr.class));
        verify(repo).flush();
    }

    @Test
    void duplicatedKeyFallsBackToTheSingleKeyLookup() {
        DocAttr first = row("A", "1");
        when(repo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(first, row("A", "2")));
        when(repo.findByDocHeaderIdAndFieldKey(DOC_ID, "A")).thenReturn(first);

        service.upsertAttrs(DOC_ID, Map.of("A", "3"));

        verify(repo).findByDocHeaderIdAndFieldKey(DOC_ID, "A");
        verify(repo).save(first);
        assertEquals("3", first.getValue());
    }
}
