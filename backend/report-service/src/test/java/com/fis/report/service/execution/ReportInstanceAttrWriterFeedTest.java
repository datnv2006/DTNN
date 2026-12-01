package com.fis.report.service.execution;

import com.fis.core.helper.MessageHelper;
import com.fis.feed.model.FeedKind;
import com.fis.feed.service.FeedService;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Số liệu báo cáo ghi bằng JDBC thô ⇒ writer phải báo FeedService (nguồn REPORT) sau khi ghi / xoá. */
class ReportInstanceAttrWriterFeedTest {

    private final FeedService feed = mock(FeedService.class);
    private ReportInstanceAttrWriter writer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        EntityManager em = mock(EntityManager.class);
        Session session = mock(Session.class);
        when(em.unwrap(Session.class)).thenReturn(session);
        when(session.doReturningWork(any())).thenAnswer(inv -> null);
        writer = new ReportInstanceAttrWriter(mock(MessageHelper.class));
        ReflectionTestUtils.setField(writer, "entityManager", em);
        ReflectionTestUtils.setField(writer, "feedService", feed);
    }

    @Test
    void chepSoLieuBaoFeedBanBaoCao() {
        writer.capture(55L, tap -> "ok");

        verify(feed).publish(FeedKind.REPORT, List.of(55L));
    }

    @Test
    void xoaSoLieuBaoFeedBanBaoCao() {
        writer.clear(56L);

        verify(feed).publish(FeedKind.REPORT, List.of(56L));
    }

    @Test
    void khongCoFeedServiceThiVanChay() {
        ReflectionTestUtils.setField(writer, "feedService", null);

        writer.clear(57L);

        verify(feed, never()).publish(anyString(), anyCollection());
    }
}
