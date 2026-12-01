package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypeConfigService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Hai thay đổi nhỏ của {@link DocHeaderServiceImpl} cho màn Quản lý văn bản: ghi lại mã loại hàng vào DOC_ATTR lúc tạo, và
 * không xoá trắng hình thức ({@code METHOD}) khi payload sửa không gửi.
 */
class DocHeaderServiceImplCategoryMethodTest {

    private static final String KEY = AppConstants.GOODS_CATEGORY_ATTR_KEY;

    @Test
    @DisplayName("không có mã loại hàng thì trả nguyên attrs (kể cả null)")
    void noCategoryKeepsAttrs() {
        Map<String, String> attrs = Map.of("A", "1");
        assertThat(DocHeaderServiceImpl.withCategoryAttr(attrs, null)).isSameAs(attrs);
        assertThat(DocHeaderServiceImpl.withCategoryAttr(attrs, "  ")).isSameAs(attrs);
        assertThat(DocHeaderServiceImpl.withCategoryAttr(null, null)).isNull();
    }

    @Test
    @DisplayName("có mã loại hàng thì ghi khoá GOODS_CATEGORY_CODE (cắt khoảng trắng), giữ các khoá khác, không đổi map gốc")
    void categoryIsAdded() {
        Map<String, String> attrs = Map.of("A", "1");
        Map<String, String> result = DocHeaderServiceImpl.withCategoryAttr(attrs, " VT-CHCN ");
        assertThat(result).containsEntry("A", "1").containsEntry(KEY, "VT-CHCN");
        assertThat(attrs).doesNotContainKey(KEY);
        assertThat(DocHeaderServiceImpl.withCategoryAttr(null, "LT")).containsExactly(Map.entry(KEY, "LT"));
    }

    @Test
    @DisplayName("giá trị đã có trong attrs (vd nhân bản) được giữ, mã trống bị ghi đè")
    void existingValueWins() {
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put(KEY, "MUOI");
        assertThat(DocHeaderServiceImpl.withCategoryAttr(attrs, "LT")).containsEntry(KEY, "MUOI");
        attrs.put(KEY, " ");
        assertThat(DocHeaderServiceImpl.withCategoryAttr(attrs, "LT")).containsEntry(KEY, "LT");
    }

    @Test
    @DisplayName("sửa không gửi METHOD thì giữ hình thức đã lưu")
    void updateKeepsMethodWhenNotSent() {
        DocHeader saved = update(null);
        assertThat(saved.getMethod()).isEqualTo("NHAP_DTHAU");
    }

    @Test
    @DisplayName("sửa có gửi METHOD thì ghi giá trị mới")
    void updateWritesMethodWhenSent() {
        DocHeader saved = update("NHAP_KHAC");
        assertThat(saved.getMethod()).isEqualTo("NHAP_KHAC");
    }

    /** Chạy {@code updateMinutes} thật trên bản ghi Dự thảo có METHOD=NHAP_DTHAU, mọi collaborator là mock. */
    private DocHeader update(String method) {
        DocHeaderServiceImpl service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        // `repo` ở lớp cha có kiểu chung BaseRepository: gán đúng DocHeaderRepository trước khi tự điền các mock còn lại
        DocHeaderRepository repo = mock(DocHeaderRepository.class);
        ReflectionTestUtils.setField(service, "repo", repo);
        mockCollaborators(service);

        DocHeader existing = new DocHeader();
        existing.setDocHeaderId(7L);
        existing.setDocTypeCode("QDNH");
        existing.setDirection("IMPORT");
        existing.setDocNo("QD-1");
        existing.setMethod("NHAP_DTHAU");
        existing.setApprovalStatus(AppConstants.ApprovalStatus.DRAFT);
        when(repo.findByIdForUpdate(7L)).thenReturn(Optional.of(existing));
        when(repo.save(any(DocHeader.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DocTypeConfigService configService = (DocTypeConfigService) ReflectionTestUtils.getField(service, "docTypeConfigService");
        when(configService.fetch(any())).thenReturn(new DocTypeConfigDto());
        DocHeaderMapper mapper = (DocHeaderMapper) ReflectionTestUtils.getField(service, "docHeaderMapper");
        when(mapper.toDto(any())).thenReturn(new DocHeaderDto());

        DocHeaderDto dto = new DocHeaderDto();
        dto.setDocHeaderId(7L);
        dto.setMethod(method);
        service.updateMinutes(dto);
        return existing;
    }

    /** Gán mock cho mọi field instance chưa có giá trị (service dùng constructor injection nên mock CALLS_REAL_METHODS để trống). */
    private static void mockCollaborators(DocHeaderServiceImpl service) {
        // Cả field kế thừa (vd `repo` nằm ở lớp cha), không chỉ field khai báo trong DocHeaderServiceImpl
        for (Class<?> c = DocHeaderServiceImpl.class; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                Class<?> type = field.getType();
                if (Modifier.isStatic(field.getModifiers()) || type.isPrimitive() || type == String.class
                        || !type.isInterface() && Modifier.isFinal(type.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    if (field.get(service) == null) {
                        field.set(service, mock(type));
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }
}
