package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật {@code UNIQUE_SCOPED} (md lenh-nhap-kho.md: "Khi tạo mới có hàng hóa trùng với lệnh đã tồn tại thì cảnh báo
 * 'Đã tồn tại lệnh nhập kho tương ứng với hàng vừa chọn'"): cùng phạm vi (hợp đồng, không có hợp đồng thì quyết định)
 * + cùng hàng ⇒ chặn lưu; chỉ khi tạo mới.
 */
class DocFieldValidationServiceUniqueScopedTest {

    private static final String MSG_KEY = "validation.goods.alreadyOrdered";
    private static final String MSG = "Đã tồn tại lệnh nhập kho tương ứng với hàng vừa chọn";

    private final MessageHelper messages = mock(MessageHelper.class,
            invocation -> MSG_KEY.equals(invocation.getArgument(0)) ? MSG : invocation.getArgument(0));
    private final DocUniqueValueChecker checker = mock(DocUniqueValueChecker.class);
    private final DocFieldValidationService service = new DocFieldValidationService(messages, checker);

    private static DocTypeConfigDto config(String severity, String ruleParam, String gridKey) {
        DocFieldRuleConfigDto rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("GOODS_ID");
        rule.setGridKey(gridKey);
        rule.setRuleKind("UNIQUE_SCOPED");
        rule.setRuleParam(ruleParam);
        rule.setMsgKey(MSG_KEY);
        rule.setSeverity(severity);
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("LNK");
        config.setRules(List.of(rule));
        return config;
    }

    private static DocTypeConfigDto config() {
        return config("ERROR", "CONTRACT_NO,DECISION_NO", "GOODS");
    }

    private static DocHeaderDto dto(Long docHeaderId, Map<String, String> attrs, String... goodsIds) {
        List<Map<String, String>> rows = java.util.Arrays.stream(goodsIds)
                .map(id -> Map.of("GOODS_ID", id)).toList();
        return DocHeaderDto.builder().docHeaderId(docHeaderId).direction("IMPORT")
                .attrs(attrs).gridAttrs(Map.of("GOODS", rows)).build();
    }

    private void existsFor(String goods, String scopeKey, String scopeValue) {
        when(checker.existsInOtherDocInScope(any(), eq("GOODS"), eq("GOODS_ID"), eq(goods), eq(scopeKey),
                eq(scopeValue))).thenReturn(true);
    }

    @Test
    @DisplayName("tạo mới, cùng hợp đồng + cùng hàng đã có lệnh khác ⇒ chặn với đúng thông báo của md")
    void blocksDuplicateOnCreate() {
        existsFor("1", "CONTRACT_NO", "C1");

        var config = config();
        var duplicate = dto(null, Map.of("CONTRACT_NO", "C1"), "1");
        assertThatThrownBy(() -> service.validate(config, duplicate))
                .isInstanceOf(ValidationException.class)
                .hasMessage(MSG);
    }

    @Test
    @DisplayName("tạo mới, hàng chưa có lệnh nào trong hợp đồng ⇒ cho lưu; phạm vi và loại chứng từ truyền đúng")
    void allowsNewGoodsAndPassesScope() {
        assertThatCode(() -> service.validate(config(), dto(null, Map.of("CONTRACT_NO", "C1"), "2")))
                .doesNotThrowAnyException();

        verify(checker).existsInOtherDocInScope(
                new DocUniqueValueChecker.UniqueScope("LNK", "IMPORT", null),
                "GOODS", "GOODS_ID", "2", "CONTRACT_NO", "C1");
    }

    @Test
    @DisplayName("không có hợp đồng thì phạm vi là quyết định")
    void fallsBackToDecisionWhenNoContract() {
        existsFor("1", "DECISION_NO", "D1");

        var config = config();
        var duplicate = dto(null, Map.of("DECISION_NO", "D1"), "1");
        assertThatThrownBy(() -> service.validate(config, duplicate))
                .isInstanceOf(ValidationException.class)
                .hasMessage(MSG);
    }

    @Test
    @DisplayName("có cả hợp đồng và quyết định thì chỉ xét theo hợp đồng")
    void contractWinsOverDecision() {
        existsFor("1", "DECISION_NO", "D1");

        assertThatCode(() -> service.validate(config(),
                dto(null, Map.of("CONTRACT_NO", "C1", "DECISION_NO", "D1"), "1"))).doesNotThrowAnyException();
        verify(checker, never()).existsInOtherDocInScope(any(), any(), any(), any(), eq("DECISION_NO"), any());
    }

    @Test
    @DisplayName("chưa chọn hợp đồng lẫn quyết định ⇒ không xác định được phạm vi, không kiểm")
    void skipsWhenScopeUnknown() {
        assertThatCode(() -> service.validate(config(), dto(null, Map.of(), "1"))).doesNotThrowAnyException();

        verify(checker, never()).existsInOtherDocInScope(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("sửa chứng từ đã có (kể cả Từ chối sửa lại) ⇒ không kiểm lại, dữ liệu cũ đã trùng không chặn việc sửa")
    void doesNotCheckOnUpdate() {
        existsFor("1", "CONTRACT_NO", "C1");

        assertThatCode(() -> service.validate(config(), dto(77L, Map.of("CONTRACT_NO", "C1"), "1")))
                .doesNotThrowAnyException();

        verify(checker, never()).existsInOtherDocInScope(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("cùng một hàng ở nhiều dòng chỉ tra một lần")
    void checksEachGoodsOnce() {
        service.validate(config(), dto(null, Map.of("CONTRACT_NO", "C1"), "3", "3", "4"));

        verify(checker, times(1)).existsInOtherDocInScope(any(), eq("GOODS"), eq("GOODS_ID"), eq("3"),
                eq("CONTRACT_NO"), eq("C1"));
        verify(checker, times(1)).existsInOtherDocInScope(any(), eq("GOODS"), eq("GOODS_ID"), eq("4"),
                eq("CONTRACT_NO"), eq("C1"));
    }

    @Test
    @DisplayName("severity WARN chỉ ghi log, không chặn")
    void warnDoesNotBlock() {
        existsFor("1", "CONTRACT_NO", "C1");

        assertThatCode(() -> service.validate(config("WARN", "CONTRACT_NO", "GOODS"),
                dto(null, Map.of("CONTRACT_NO", "C1"), "1"))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("thiếu RULE_PARAM hoặc đặt trên trường đầu form ⇒ bỏ qua, không lỗi")
    void ignoresMisconfiguredRule() {
        assertThat(config("ERROR", null, "GOODS").getRules()).hasSize(1);
        assertThatCode(() -> service.validate(config("ERROR", null, "GOODS"),
                dto(null, Map.of("CONTRACT_NO", "C1"), "1"))).doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config("ERROR", "CONTRACT_NO", null),
                dto(null, Map.of("CONTRACT_NO", "C1"), "1"))).doesNotThrowAnyException();

        verify(checker, never()).existsInOtherDocInScope(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("checker truyền xuống repository đúng danh sách trạng thái loại trừ (Đã hủy, Từ chối)")
    void checkerExcludesCancelledAndRejected() {
        var repository = mock(com.fis.configengine.repository.DocGridAttrRepository.class);
        var real = new DocUniqueValueChecker(mock(com.fis.configengine.repository.DocAttrRepository.class), repository);

        real.existsInOtherDocInScope(new DocUniqueValueChecker.UniqueScope("LNK", "IMPORT", null),
                "GOODS", "GOODS_ID", "1", "CONTRACT_NO", "C1");

        verify(repository).existsValueInScope("GOODS", "GOODS_ID", "1", "CONTRACT_NO", "C1",
                "LNK", "IMPORT", List.of("DaHuy", "TuChoi"));
    }
}
