package com.fis.feed.listener;

import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedKind;
import com.fis.feed.service.FeedService;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Hibernate listener (khuôn {@code EntityAuditListener}): bắt INSERT/UPDATE/DELETE rồi chuyển thành {@link FeedChange}
 * cho {@link FeedService} (gom theo transaction, đẩy sau commit).
 *
 * <ul>
 *   <li>{@code DOC_HEADER} / {@code DOC_ATTR} / {@code DOC_GRID_ATTR} / {@code DOC_CROSS_REF} / {@code DOC_CONTENT}
 *       ⇒ DOC, khoá {@code DOC_HEADER_ID};</li>
 *   <li>{@code REPORT_INSTANCE} ⇒ REPORT, khoá {@code REPORT_INSTANCE_ID};</li>
 *   <li>bảng khác có cấu hình TABLE đang bật ⇒ TABLE, khoá chính.</li>
 * </ul>
 *
 * Giá trị cột lấy theo TÊN CỘT vật lý qua metamodel Hibernate (không theo tên thuộc tính Java), nên không phụ thuộc
 * entity của từng service đặt tên thuộc tính thế nào. Chỉ bật khi {@code feed.enabled=true}. Không bao giờ ném.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "feed", name = "enabled", havingValue = "true")
public class DataFeedListener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    private static final String DOC_HEADER = "DOC_HEADER";
    private static final String REPORT_INSTANCE = "REPORT_INSTANCE";
    private static final Set<String> DOC_CHILDREN =
            Set.of("DOC_ATTR", "DOC_GRID_ATTR", "DOC_CROSS_REF", "DOC_CONTENT");

    private final FeedService feedService;

    public DataFeedListener(FeedService feedService) {
        this.feedService = feedService;
    }

    @Override
    public void onPostInsert(PostInsertEvent event) {
        capture(event.getPersister(), event.getId(), event.getState(), false);
    }

    @Override
    public void onPostUpdate(PostUpdateEvent event) {
        capture(event.getPersister(), event.getId(), event.getState(), false);
    }

    @Override
    public void onPostDelete(PostDeleteEvent event) {
        capture(event.getPersister(), event.getId(), event.getDeletedState(), true);
    }

    private void capture(EntityPersister persister, Object id, Object[] state, boolean deleted) {
        try {
            String table = tableName(persister);
            if (table != null) {
                dispatch(table, persister, id, state, deleted);
            }
        } catch (RuntimeException ex) {
            // không bao giờ làm vỡ transaction nghiệp vụ vì lỗi feed
            log.warn("Feed capture failed: {}", ex.getMessage());
        }
    }

    private void dispatch(String table, EntityPersister persister, Object id, Object[] state, boolean deleted) {
        if (DOC_HEADER.equals(table)) {
            captureDocHeader(persister, id, state, deleted);
        } else if (DOC_CHILDREN.contains(table)) {
            captureDocChild(persister, state);
        } else if (REPORT_INSTANCE.equals(table)) {
            captureReport(persister, id, state, deleted);
        } else if (feedService.interested(FeedKind.TABLE, table) && isSimpleId(id)) {
            feedService.enqueue(java.util.List.of(new FeedChange(FeedKind.TABLE, table, String.valueOf(id), deleted)));
        }
    }

    private void captureDocHeader(EntityPersister persister, Object id, Object[] state, boolean deleted) {
        if (feedService.interested(FeedKind.DOC, null) && id != null) {
            // xoá cứng cần biết loại chứng từ để chỉ báo da_xoa cho đúng cấu hình
            String type = deleted ? text(columnValue(persister, state, "DOC_TYPE_CODE")) : null;
            feedService.enqueue(java.util.List.of(new FeedChange(FeedKind.DOC, type, String.valueOf(id), deleted)));
        }
    }

    private void captureDocChild(EntityPersister persister, Object[] state) {
        if (feedService.interested(FeedKind.DOC, null)) {
            String key = text(columnValue(persister, state, "DOC_HEADER_ID"));
            if (key != null) {
                feedService.enqueue(java.util.List.of(new FeedChange(FeedKind.DOC, null, key, false)));
            }
        }
    }

    private void captureReport(EntityPersister persister, Object id, Object[] state, boolean deleted) {
        if (feedService.interested(FeedKind.REPORT, null) && id != null) {
            // xoá cứng cần biết báo cáo nào để không báo da_xoa cho mọi cấu hình REPORT (C5)
            Object configId = deleted ? columnValue(persister, state, "REPORT_CONFIG_ID") : null;
            String ref = configId == null ? null : FeedChange.REPORT_CONFIG_REF_PREFIX + configId;
            feedService.enqueue(java.util.List.of(
                    new FeedChange(FeedKind.REPORT, ref, String.valueOf(id), deleted)));
        }
    }

    private static boolean isSimpleId(Object id) {
        return id instanceof Number || id instanceof CharSequence;
    }

    /** Giá trị của cột vật lý {@code column} trong {@code state} (so tên không phân biệt hoa thường); không có thì null. */
    static Object columnValue(EntityPersister persister, Object[] state, String column) {
        if (state == null) {
            return null;
        }
        String[] names = persister.getPropertyNames();
        for (int i = 0; i < names.length && i < state.length; i++) {
            AttributeMapping mapping = persister.findAttributeMapping(names[i]);
            if (mapping instanceof SelectableMapping sm && !sm.isFormula()
                    && column.equalsIgnoreCase(bare(sm.getSelectionExpression()))) {
                return state[i];
            }
        }
        return null;
    }

    /** Tên bảng vật lý HOA (bỏ schema, bỏ dấu nháy) — như {@code EntityAuditListener}. */
    static String tableName(EntityPersister persister) {
        if (persister instanceof AbstractEntityPersister aep && aep.getTableName() != null) {
            return bare(aep.getTableName()).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    private static String bare(String name) {
        return name.substring(name.lastIndexOf('.') + 1).replace("\"", "").replace("`", "");
    }

    private static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }
}
