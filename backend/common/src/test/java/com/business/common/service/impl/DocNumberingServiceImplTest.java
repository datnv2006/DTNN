package com.business.common.service.impl;

import com.business.common.dto.DocNumberingRequest;
import com.fis.common.constants.ZoneIdConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Cấp số dùng chung: đọc DOC_TYPE + view ngữ cảnh người lập, tăng DOC_NO_COUNTER, dựng số. */
class DocNumberingServiceImplTest {

    private static final String YEAR = String.valueOf(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear());

    private NamedParameterJdbcTemplate jdbc;
    private DocNumberingServiceImpl service;

    @BeforeEach
    void setUp() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        service = new DocNumberingServiceImpl(jdbc);
        when(jdbc.queryForList(contains("FROM DOC_TYPE"), any(SqlParameterSource.class))).thenReturn(List.of(Map.of(
                "DOC_TYPE_ID", 387, "DOC_TYPE_CODE", "BBBGK", "SYMBOL", "BBBGK",
                "NUMBERING_RULE", "{MaChungTu}-{So}-{Nam}-{ChiCuc}-{Phong}")));
        when(jdbc.queryForObject(contains("FOR UPDATE"), any(SqlParameterSource.class), eq(Number.class))).thenReturn(6);
    }

    private void userContext(Map<String, Object> row) {
        when(jdbc.queryForList(contains("V_DOC_NO_USER_CONTEXT"), any(SqlParameterSource.class))).thenReturn(List.of(row));
    }

    @Test
    @DisplayName("Người lập thuộc Phòng QLHDT của CCKVI: số đủ Chi cục + Phòng, đếm theo đơn vị của view")
    void buildsNumberFromUserContext() {
        userContext(Map.of("COUNTER_UNIT_ID", 121, "CHI_CUC_CODE", "CCKVI", "PHONG_CODE", "QLHDT"));

        String docNo = service.next(DocNumberingRequest.builder().docTypeCode("BBBGK").username("phamthikimoanh").build());

        assertThat(docNo).isEqualTo("BBBGK-0007-" + YEAR + "-CCKVI-QLHDT");
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("UPDATE DOC_NO_COUNTER"), params.capture());
        assertThat(params.getValue().getValue("nextSeq")).isEqualTo(7);
        assertThat(params.getValue().getValue("unitId")).isEqualTo(121L);
        assertThat(params.getValue().getValue("objectId")).isEqualTo(387L);
        assertThat(params.getValue().getValue("objectType")).isEqualTo("DOC_TYPE");
    }

    @Test
    @DisplayName("Nơi gọi ghi đè Chi cục + đơn vị đếm (Sổ BQ theo vị trí kho); Phòng vẫn lấy theo người lập")
    void callerOverridesWin() {
        userContext(Map.of("COUNTER_UNIT_ID", 121, "CHI_CUC_CODE", "CCKVI", "PHONG_CODE", "QLHDT"));

        String docNo = service.next(DocNumberingRequest.builder().docTypeCode("BBBGK").username("u")
                .counterUnitId(2L).token("ChiCuc", "CC-HN").build());

        assertThat(docNo).isEqualTo("BBBGK-0007-" + YEAR + "-CC-HN-QLHDT");
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("MERGE INTO DOC_NO_COUNTER"), params.capture());
        assertThat(params.getValue().getValue("unitId")).isEqualTo(2L);
    }

    @Test
    @DisplayName("View chưa tạo / lỗi: vẫn cấp số (bỏ Chi cục, Phòng), đếm vào đơn vị 0 — không chặn lưu chứng từ")
    void viewMissingStillNumbers() {
        when(jdbc.queryForList(contains("V_DOC_NO_USER_CONTEXT"), any(SqlParameterSource.class)))
                .thenThrow(new DataAccessResourceFailureException("ORA-00942: table or view does not exist"));

        String docNo = service.next(DocNumberingRequest.builder().docTypeCode("BBBGK").username("u").build());

        assertThat(docNo).isEqualTo("BBBGK-0007-" + YEAR);
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("MERGE INTO DOC_NO_COUNTER"), params.capture());
        assertThat(params.getValue().getValue("unitId")).isEqualTo(0L);
    }

    @Test
    @DisplayName("Nguyên tắc không có {ChiCuc}: cả loại chứng từ chung một dãy (đơn vị 0) để 2 Chi cục không ra trùng số")
    void ruleWithoutBranchUsesSharedCounter() {
        when(jdbc.queryForList(contains("FROM DOC_TYPE"), any(SqlParameterSource.class))).thenReturn(List.of(Map.of(
                "DOC_TYPE_ID", 9, "DOC_TYPE_CODE", "TEST_BBGN", "NUMBERING_RULE", "{Ma}/{So}/{Nam}")));
        userContext(Map.of("COUNTER_UNIT_ID", 121, "CHI_CUC_CODE", "CCKVI"));

        assertThat(service.next(DocNumberingRequest.builder().docTypeCode("TEST_BBGN").username("u").counterUnitId(2L).build()))
                .isEqualTo("0007/" + YEAR);
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("MERGE INTO DOC_NO_COUNTER"), params.capture());
        assertThat(params.getValue().getValue("unitId")).isEqualTo(0L);
    }

    @Test
    @DisplayName("Không có loại chứng từ: trả null, KHÔNG tăng bộ đếm")
    void unknownDocTypeReturnsNull() {
        when(jdbc.queryForList(contains("FROM DOC_TYPE"), any(MapSqlParameterSource.class))).thenReturn(List.of());

        assertThat(service.next(DocNumberingRequest.builder().docTypeCode("KHONG_CO").build())).isNull();
        assertThat(service.next(DocNumberingRequest.builder().docTypeCode(" ").build())).isNull();
        verify(jdbc, never()).update(anyString(), any(SqlParameterSource.class));
    }
}
