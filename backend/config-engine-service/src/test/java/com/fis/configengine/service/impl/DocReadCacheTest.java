package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocContentRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.configengine.service.DocContentService;
import com.fis.configengine.service.DocGridAttrService;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.spi.DataPermissionResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link DocReadCache}: ngoài lượt không đệm; trong lượt đọc theo lô; DOC_HEADER có luật thì kiểm phạm vi theo lô. */
class DocReadCacheTest {

    private final DocHeaderRepository headers = mock(DocHeaderRepository.class);
    private final DocCrossRefRepository refs = mock(DocCrossRefRepository.class);
    private final DocAttrRepository attrs = mock(DocAttrRepository.class);
    private final DocContentRepository contents = mock(DocContentRepository.class);
    private final DocGridAttrService grids = mock(DocGridAttrService.class);
    private final DataPermissionResolver resolver = mock(DataPermissionResolver.class);
    private DocReadCache cache;
    /** Id thấy được khi câu bị chèn luật (không bỏ phạm vi). */
    private final Set<Long> visibleToUser = Set.of(1L, 2L);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocExecutionConfig exec = mock(DocExecutionConfig.class);
        when(exec.text("doc-type-codes")).thenReturn("QDNH,QDXH");
        ObjectProvider<DataPermissionResolver> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(resolver);
        when(resolver.scopedEntities()).thenReturn(Set.of("DOC_HEADER"));
        when(headers.findAllById(any())).thenAnswer(inv -> {
            List<DocHeader> out = new ArrayList<>();
            for (Long id : (Iterable<Long>) inv.getArgument(0)) {
                if (id <= 3 && (DataScopeContext.isBypassed() || visibleToUser.contains(id))) {
                    out.add(DocHeader.builder().docHeaderId(id).docTypeCode(id == 1 ? "QDNH" : "PNK").status(id == 3 ? 0 : 1).build());
                }
            }
            return out;
        });
        when(refs.findByDocHeaderIdIn(anyCollection())).thenReturn(List.of(
                DocCrossRef.builder().docHeaderId(2L).linkDocHeaderId(1L).linkType("DECISION").build()));
        when(refs.findByLinkDocHeaderIdIn(anyCollection())).thenReturn(List.of(
                DocCrossRef.builder().docHeaderId(2L).linkDocHeaderId(1L).linkType("DECISION").build()));
        when(attrs.findByDocHeaderIdIn(anyList())).thenReturn(List.of(
                DocAttr.builder().docHeaderId(1L).fieldKey("A").value("x").build(),
                DocAttr.builder().docHeaderId(2L).fieldKey("B").value("y").build()));
        when(contents.findByDocHeaderIdIn(anyCollection())).thenReturn(List.of());
        cache = new DocReadCache(headers, refs, attrs, contents, mock(DocContentService.class), grids,
                mock(com.fis.configengine.repository.DocGridAttrRepository.class),
                mock(WarehouseRepository.class), exec, provider);
    }

    /** Đệm đang dùng được thì không được chạm DB: gọi tới là test đỏ. */
    private static <T> Supplier<T> mustNotReadDb() {
        return () -> {
            throw new AssertionError("không được đọc DB khi đệm dùng được");
        };
    }

    @Test
    void outsideAPassEveryReadFallsBackToTheCallersDbRead() {
        DocHeader dbHeader = DocHeader.builder().docHeaderId(9L).status(1).build();
        List<DocCrossRef> dbRefs = List.of(DocCrossRef.builder().docHeaderId(8L).build());
        Map<String, String> dbAttrs = Map.of("DB", "1");
        Map<String, List<Map<String, String>>> dbGrids = Map.of("G", List.of());
        assertThat(cache.findById(1L, () -> Optional.of(dbHeader))).containsSame(dbHeader);
        assertThat(cache.findActiveById(1L, () -> Optional.of(dbHeader))).containsSame(dbHeader);
        assertThat(cache.findById(1L, Optional::empty)).isEmpty();
        assertThat(cache.existsActive(1L, () -> true)).isTrue();
        assertThat(cache.existsActive(1L, () -> false)).isFalse();
        assertThat(cache.findAllById(List.of(1L), () -> List.of(dbHeader))).containsExactly(dbHeader);
        assertThat(cache.attrs(1L, () -> dbAttrs)).isSameAs(dbAttrs);
        assertThat(cache.attrValue(1L, "DB", () -> Optional.of("1"))).contains("1");
        assertThat(cache.refsTo(1L, "DECISION", () -> dbRefs)).isSameAs(dbRefs);
        assertThat(cache.refsFrom(1L, "DECISION", () -> dbRefs)).isSameAs(dbRefs);
        assertThat(cache.grids(1L, () -> dbGrids)).isSameAs(dbGrids);
        verify(headers, never()).findAllById(any());
    }

    @Test
    void insideAPassACachedAbsentRowIsEmptyAndDoesNotFallBackToDb() {
        cache.run(() -> {
            cache.preloadHeaders(List.of(1L, 2L, 3L));
            // có trong đệm
            assertThat(cache.findById(1L, mustNotReadDb())).isPresent();
            assertThat(cache.findActiveById(1L, mustNotReadDb())).isPresent();
            assertThat(cache.existsActive(1L, () -> {
                throw new AssertionError("không được đọc DB");
            })).isTrue();
            // đệm biết là không có / không còn hiệu lực (id 3 STATUS=0, id 99 không tồn tại) ⇒ vẫn không gọi DB
            assertThat(cache.findActiveById(99L, mustNotReadDb())).isEmpty();
            assertThat(DataScopeContext.runUnscoped(() -> cache.findActiveById(3L, mustNotReadDb()))).isEmpty();
            assertThat(DataScopeContext.runUnscoped(() -> cache.existsActive(3L, () -> {
                throw new AssertionError("không được đọc DB");
            }))).isFalse();
        });
    }

    @Test
    void scopedReadsReturnOnlyVisibleRowsAndCheckTheScopeOncePerBatch() {
        cache.run(() -> {
            cache.preloadHeaders(List.of(1L, 2L, 3L));
            // Không bỏ phạm vi: 3 bị ẩn (không nằm trong phạm vi user), 1-2 thấy
            assertThat(cache.findAllById(List.of(1L, 2L, 3L), mustNotReadDb())).extracting(DocHeader::getDocHeaderId).containsExactly(1L, 2L);
            assertThat(cache.findById(3L, mustNotReadDb())).isEmpty();
            // Bỏ phạm vi: thấy cả 3 (kể cả bản xoá mềm khi đọc theo findById), findActiveById lọc STATUS=0
            assertThat(DataScopeContext.runUnscoped(() -> cache.findById(3L, mustNotReadDb()))).isPresent();
            assertThat(DataScopeContext.runUnscoped(() -> cache.findActiveById(3L, mustNotReadDb()))).isEmpty();
        });
        // 1 câu bỏ phạm vi (nạp) + 1 câu có chèn luật (kiểm phạm vi cho cả lô)
        verify(headers, times(2)).findAllById(any());
    }

    @Test
    void linksAndAttributesAreReadInBatchesAndCopiesAreReturned() {
        cache.run(() -> {
            cache.preloadHeaders(List.of(1L, 2L));
            cache.group(List.of(1L, 2L));
            assertThat(cache.preloadRefs(List.of(1L, 2L))).isTrue();
            assertThat(cache.refsTo(1L, "DECISION", mustNotReadDb())).hasSize(1);
            assertThat(cache.refsFrom(2L, "DECISION", mustNotReadDb())).hasSize(1);
            assertThat(cache.refsTo(1L, "REPLACED_DOC", mustNotReadDb())).isEmpty();
            Map<String, String> a1 = cache.attrs(1L, mustNotReadDb());
            a1.put("MUTATED", "1");
            assertThat(cache.attrs(1L, mustNotReadDb())).containsExactly(Map.entry("A", "x"));
            assertThat(cache.attrs(2L, mustNotReadDb())).containsExactly(Map.entry("B", "y"));
            assertThat(cache.attrValue(2L, "B", mustNotReadDb())).contains("y");
            assertThat(cache.attrValue(2L, "NONE", mustNotReadDb())).isEmpty();
        });
        verify(refs, times(1)).findByLinkDocHeaderIdIn(anyCollection());
        verify(attrs, times(1)).findByDocHeaderIdIn(anyList());
    }

    @Test
    void chunksRespectTheOracleInLimit() {
        List<Long> ids = new ArrayList<>();
        for (long i = 0; i < 2000; i++) {
            ids.add(i);
        }
        Collection<List<Long>> chunks = DocReadCache.chunks(ids);
        assertThat(chunks).hasSize(3).allMatch(c -> c.size() <= DocReadCache.IN_LIMIT);
    }
}
