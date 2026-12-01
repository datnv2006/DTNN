package com.fis.feed.listener;

import com.fis.feed.listener.testentity.TestDocAttr;
import com.fis.feed.listener.testentity.TestDocHeader;
import com.fis.feed.listener.testentity.TestReportInstance;
import com.fis.feed.listener.testentity.TestStockInventory;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedKind;
import com.fis.feed.service.FeedService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Chạy listener trên metamodel Hibernate THẬT: khoá DOC_HEADER_ID lấy theo TÊN CỘT (thuộc tính Java đặt tên khác),
 * DOC_ATTR của cùng chứng từ ra cùng khoá, bảng thường chỉ đẩy khi có cấu hình TABLE.
 */
@DataJpaTest
@EntityScan(basePackages = {"com.fis.feed.listener.testentity", "com.fis.feed.entity"})
@org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackages = "com.fis.feed.repository",
        repositoryBaseClass = com.fis.data.repository.impl.BaseRepositoryImpl.class)
class DataFeedListenerHibernateTest {

    @Autowired
    private EntityManagerFactory emf;
    @Autowired
    private TestEntityManager tem;

    /** Context được cache giữa các test ⇒ SessionFactory dùng chung: đăng ký listener MỘT lần, reset mock mỗi test. */
    private static final FeedService feedService = mock(FeedService.class);
    private static boolean registered;

    @BeforeEach
    void register() {
        org.mockito.Mockito.reset(feedService);
        when(feedService.interested(eq(FeedKind.DOC), any())).thenReturn(true);
        when(feedService.interested(eq(FeedKind.REPORT), any())).thenReturn(true);
        when(feedService.interested(eq(FeedKind.TABLE), anyString()))
                .thenAnswer(i -> "STOCK_INVENTORY".equals(i.getArgument(1)));
        if (registered) {
            return;
        }
        registered = true;
        DataFeedListener listener = new DataFeedListener(feedService);
        EventListenerRegistry registry = emf.unwrap(SessionFactoryImplementor.class).getServiceRegistry()
                .getService(EventListenerRegistry.class);
        registry.appendListeners(EventType.POST_INSERT, listener);
        registry.appendListeners(EventType.POST_UPDATE, listener);
        registry.appendListeners(EventType.POST_DELETE, listener);
    }

    @SuppressWarnings("unchecked")
    private List<FeedChange> captured(int times) {
        ArgumentCaptor<Collection<FeedChange>> cap = ArgumentCaptor.forClass(Collection.class);
        verify(feedService, times(times)).enqueue(cap.capture());
        return cap.getAllValues().stream().flatMap(Collection::stream).toList();
    }

    @Test
    void docAttrLayKhoaTheoTenCotDocHeaderId() {
        TestDocAttr a = new TestDocAttr();
        a.ownerDocument = 777L;
        a.key = "soPhieu";
        tem.persistAndFlush(a);

        assertThat(captured(1)).containsExactly(new FeedChange(FeedKind.DOC, null, "777", false));
    }

    @Test
    void docHeaderXoaMangLoaiChungTuVaCoCoXoa() {
        TestDocHeader h = new TestDocHeader();
        h.id = 5L;
        h.type = "PNK";
        tem.persistAndFlush(h);
        EntityManager em = tem.getEntityManager();
        em.remove(em.find(TestDocHeader.class, 5L));
        em.flush();

        assertThat(captured(2)).containsExactly(
                new FeedChange(FeedKind.DOC, null, "5", false),
                new FeedChange(FeedKind.DOC, "PNK", "5", true));
    }

    @Test
    void c5XoaCungReportInstanceMangReportConfigIdDeChiDayDungCauHinh() {
        TestReportInstance r = new TestReportInstance();
        r.id = 500L;
        r.configId = 7L;
        tem.persistAndFlush(r);
        EntityManager em = tem.getEntityManager();
        em.remove(em.find(TestReportInstance.class, 500L));
        em.flush();

        assertThat(captured(2)).containsExactly(
                new FeedChange(FeedKind.REPORT, null, "500", false),
                new FeedChange(FeedKind.REPORT, "#7", "500", true));
    }

    @Test
    void bangThuongChiDayKhiCoCauHinhTable() {
        TestStockInventory l = new TestStockInventory();
        l.id = 9L;
        l.qty = 3L;
        tem.persistAndFlush(l);

        assertThat(captured(1)).containsExactly(new FeedChange(FeedKind.TABLE, "STOCK_INVENTORY", "9", false));
    }
}
