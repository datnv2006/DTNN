package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.SqlProvider;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Câu tìm văn bản con theo Số văn bản căn cứ dùng tham số có tên (câu SQL là hằng — không ghép động, S2077): sau khi
 * Spring nở {@code :numbers} phải ra đúng số dấu {@code ?} và bind đúng thứ tự như bản ghép tay trước đây.
 */
class DocBasisLinksChildrenByNumberSqlTest {

    @Test
    void expandsNumbersAndBindsInTheOriginalPositionalOrder() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        List<String> sqls = new ArrayList<>();
        PreparedStatement ps = mock(PreparedStatement.class);
        Connection con = mock(Connection.class);
        when(con.prepareStatement(anyString())).thenReturn(ps);
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString(1)).thenReturn("QD-1");
        when(rs.getLong(2)).thenReturn(11L);
        doAnswer(inv -> {
            PreparedStatementCreator psc = inv.getArgument(0);
            sqls.add(((SqlProvider) psc).getSql());
            psc.createPreparedStatement(con);
            ((RowCallbackHandler) inv.getArgument(1)).processRow(rs);
            return null;
        }).when(jdbc).query(any(PreparedStatementCreator.class), any(RowCallbackHandler.class));

        DocBasisLinks links = new DocBasisLinks(jdbc, TestExecConfig.seeded(), mock(DocCrossRefRepository.class),
                mock(DocHeaderRepository.class), mock(DocWorkflowSupport.class), mock(DocFieldLinkSync.class),
                new DocApprovalStatusCatalog(jdbc));

        Map<Long, List<Long>> result = links.childIdsByNumber(List.of(importDecision(1L, "QD-1"), importDecision(2L, " QD-2 ")));

        assertThat(sqls).hasSize(1);
        String sql = sqls.get(0);
        assertThat(sql).contains("a.VALUE IN (?, ?)").doesNotContain(":");
        assertThat(sql.chars().filter(c -> c == '?').count()).isEqualTo(7);
        var order = inOrder(ps);
        order.verify(ps).setString(1, "DECISION");
        order.verify(ps).setString(2, "DECISION");
        order.verify(ps).setString(3, "QD-1");
        order.verify(ps).setString(4, "QD-2");
        order.verify(ps).setString(5, "IMPORT");
        order.verify(ps).setString(6, "DECISION");
        order.verify(ps).setString(7, "DECISION");
        // Ứng viên 11 không có liên kết DECISION trỏ về cha ⇒ bị lọc; cả 2 cha vẫn có khoá với danh sách rỗng
        assertThat(result).containsOnlyKeys(1L, 2L).allSatisfy((k, v) -> assertThat(v).isEmpty());
    }

    private static DocHeader importDecision(Long id, String docNo) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(id);
        h.setDirection("IMPORT");
        h.setDocNo(docNo);
        return h;
    }
}
