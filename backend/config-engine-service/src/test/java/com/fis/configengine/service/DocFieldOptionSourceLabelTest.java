package com.fis.configengine.service;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Nhãn nguồn câu SQL cấu hình — phân quyền dữ liệu ghi nhãn này vào log cảnh báo khi câu không phân tích được (chạy
 * không lọc). Nhãn phải chỉ ra loại chứng từ / ô / lưới / dòng cấu hình giữ câu và KHÔNG chứa giá trị tham số.
 */
class DocFieldOptionSourceLabelTest {

    @Test
    void labelPointsToTheFieldRowThatOwnsTheSql() {
        DocTypeField field = DocTypeField.builder().docTypeFieldId(16696L).docTypeId(41L).fieldKey("DOC_QTY").gridKey("GOODS")
                .sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM DUAL").build();
        assertEquals("docType=PNK field=DOC_QTY grid=GOODS source=DOC_TYPE_FIELD#16696",
                DocFieldOptionService.sourceLabel("PNK", field, null));
    }

    @Test
    void labelFallsBackToTheFieldKeyRowAndDocTypeIdWhenCodeUnknown() {
        DocTypeField field = DocTypeField.builder().docTypeFieldId(20409L).docTypeId(7L).fieldKey("CONTRACT_NO").build();
        DocFieldKey key = DocFieldKey.builder().docFieldKeyId(86L).fieldKey("CONTRACT_NO").build();
        assertEquals("docType=#7 field=CONTRACT_NO source=DOC_FIELD_KEY#86", DocFieldOptionService.sourceLabel(null, field, key));
    }

    @Test
    void membershipQueryRunsInsideTheLabelAndClearsItAfterwards() {
        EntityManager entityManager = mock(EntityManager.class);
        Query query = mock(Query.class);
        DocFieldOptionService service = new DocFieldOptionService(mock(DocTypeRepository.class),
                mock(DocTypeFieldRepository.class), mock(DocFieldKeyRepository.class), mock(MessageHelper.class),
                mock(DocFieldApiOptionLoader.class), mock(PlatformTransactionManager.class), mock(UserDirectory.class));
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        AtomicReference<String> seen = new AtomicReference<>();
        when(query.getResultList()).thenAnswer(inv -> {
            seen.set(DataScopeContext.sourceLabel());
            return List.of(1);
        });
        DocTypeField field = DocTypeField.builder().docTypeFieldId(24067L).docTypeId(9L).fieldKey("WAREHOUSE_ID")
                .sourceKind("SQL").sourceRef("SELECT WAREHOUSE_ID VALUE FROM WAREHOUSE WHERE PARENT_ID = :DECISION_NO").build();

        service.containsSqlOption(field, null, Map.of("DECISION_NO", "QĐ-bí-mật-01"), "5");

        assertEquals("docType=#9 field=WAREHOUSE_ID source=DOC_TYPE_FIELD#24067", seen.get());
        assertNull(DataScopeContext.sourceLabel());
    }
}
