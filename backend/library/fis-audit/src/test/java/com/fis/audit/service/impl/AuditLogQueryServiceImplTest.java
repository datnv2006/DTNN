package com.fis.audit.service.impl;

import com.fis.audit.document.TableLog;
import com.fis.audit.model.request.AuditLogFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Điều kiện lọc tên bảng của {@link AuditLogQueryServiceImpl#searchAuditLogs}: tìm CHỨA, không phân biệt
 * hoa thường (quy tắc chung "Tìm nhanh"). Trước 09/10 khớp chính xác — gõ "REGULATION" ra rỗng.
 *
 * @since 09/10/2026
 */
@ExtendWith(MockitoExtension.class)
class AuditLogQueryServiceImplTest {

    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private MessageHelper messageHelper;
    @InjectMocks
    private AuditLogQueryServiceImpl service;

    @Test
    @DisplayName("Tên bảng lọc bằng regex chứa, ignore-case, ký tự đặc biệt được escape")
    void tableName_containsIgnoreCase_literalSafe() {
        Object regex = captureCriteria("  regulation.  ").get("tableName");

        // Criteria.regex(String, "i") ⇒ java.util.regex.Pattern có cờ CASE_INSENSITIVE
        assertThat(regex).isInstanceOf(Pattern.class);
        Pattern pattern = (Pattern) regex;
        assertThat(pattern.flags() & Pattern.CASE_INSENSITIVE).isNotZero();
        // trim + escape: dấu "." là ký tự thường, không phải "mọi ký tự"
        assertThat(pattern.pattern()).isEqualTo(Pattern.quote("regulation."));
        assertThat(pattern.matcher("DOC_REGULATION.X").find()).isTrue();
        assertThat(pattern.matcher("REGULATIONX").find()).isFalse();
    }

    @Test
    @DisplayName("Mã ứng dụng lọc khớp CHÍNH XÁC sau khi trim + HOA (dùng được index appCode + actionDate)")
    void appCode_exactUpperCase() {
        AuditLogFilterRequest filter = new AuditLogFilterRequest();
        filter.setAppCode(" qlvb ");

        assertThat(captureCriteria(filter)).containsEntry("appCode", "QLVB");
    }

    private Document captureCriteria(String tableName) {
        AuditLogFilterRequest filter = new AuditLogFilterRequest();
        filter.setTableName(tableName);
        return captureCriteria(filter);
    }

    private Document captureCriteria(AuditLogFilterRequest filter) {
        when(mongoTemplate.count(any(Query.class), eq(TableLog.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(TableLog.class))).thenReturn(List.of());

        SearchRequest<AuditLogFilterRequest> request = new SearchRequest<>();
        request.setFilter(filter);

        service.searchAuditLogs(request);

        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(captor.capture(), eq(TableLog.class));
        Document query = captor.getValue().getQueryObject();
        // 1 điều kiện ⇒ andOperator bọc trong $and
        @SuppressWarnings("unchecked")
        List<Document> and = (List<Document>) query.get("$and");
        return and.get(0);
    }
}
