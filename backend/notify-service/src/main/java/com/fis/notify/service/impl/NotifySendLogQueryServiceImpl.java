package com.fis.notify.service.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.dto.InboxItemDto;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.model.request.NotifySendLogFilterRequest;
import com.fis.notify.repository.mongo.NotifySendLogRepository;
import com.fis.notify.service.NotifyClientAppRouter;
import com.fis.notify.service.NotifySendLogQueryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tra cứu log gửi + hộp thư kênh WEB.
 *
 * <p>Dùng {@code MongoTemplate} + {@code Criteria} (không phải derived query): 12 điều kiện lọc
 * tuỳ chọn, trong đó có khoảng thời gian và tìm-chứa trên 2 field.
 *
 * <p><b>KHÔNG {@code @Transactional}</b> — Mongo, không có transaction để tham gia.
 *
 * @since 2026-09-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifySendLogQueryServiceImpl implements NotifySendLogQueryService {

    private static final int MAX_PAGE_SIZE = 200;
    private static final String CHANNEL_WEB = "WEB";

    private static final String FIELD_CREATED_AT = "createdAt";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_RECIPIENT = "recipient";
    private static final String FIELD_EVENT_CODE = "eventCode";

    /**
     * Field là TIỀN TỐ của một index thật (xem {@code NotifySendLog}) — xem javadoc {@link #sortOf}.
     *
     * <p>Cố ý KHÔNG có {@code channelCode}: nó là thành phần THỨ HAI của
     * {@code ix_send_event_channel}, không phải tiền tố, nên sort riêng theo nó vẫn buộc Mongo sắp
     * trong bộ nhớ — đúng thứ danh sách này tồn tại để tránh.
     */
    private static final Set<String> SORTABLE_FIELDS =
            Set.of(FIELD_CREATED_AT, FIELD_STATUS, FIELD_EVENT_CODE, FIELD_RECIPIENT);

    private final MongoTemplate mongoTemplate;
    private final NotifySendLogRepository repository;

    @Override
    public PageableResponse<NotifySendLog> search(SearchRequest<NotifySendLogFilterRequest> request) {
        NotifySendLogFilterRequest f = request.getFilter() != null
                ? request.getFilter() : new NotifySendLogFilterRequest();
        return page(build(f), request, null);
    }

    @Override
    public PageableResponse<InboxItemDto> inbox(SearchRequest<NotifySendLogFilterRequest> request,
                                                String username, NotifyClientAppRouter.WebApp app) {
        NotifySendLogFilterRequest f = request.getFilter() != null
                ? request.getFilter() : new NotifySendLogFilterRequest();
        // XOÁ hai điều kiện này khỏi filter của client rồi tự đặt lại. Tin filter ở đây là để bất
        // kỳ ai đọc hộp thư của người khác chỉ bằng cách sửa body request.
        //
        // Xoá chứ không chỉ "đặt thêm": để cả hai thì `$and` chứa recipient=<người khác> VÀ
        // recipient=<mình> -> luôn rỗng. An toàn, nhưng người dùng thấy hộp thư trống mà không
        // hiểu vì sao.
        f.setRecipient(null);
        f.setChannelCode(null);

        Criteria criteria = build(f);
        inboxScope(criteria, username, app);

        // Tie-break _id BẮT BUỘC, y như sortOf(): thiếu nó là trang 2 lặp/bỏ dòng của trang 1.
        // createdAt là Instant lưu dạng BSON date (chỉ tới millisecond) và một sự kiện gửi cho
        // nhiều người ghi trong cùng vài ms -> trùng mốc là chuyện thường, không phải hiếm.
        PageableResponse<NotifySendLog> raw = page(criteria, request,
                Sort.by(Sort.Order.desc(FIELD_CREATED_AT), Sort.Order.desc("_id")));

        return PageableResponse.<InboxItemDto>builder()
                .content(raw.getContent().stream().map(doc -> toInboxItem(doc, app)).toList())
                .pageNumber(raw.getPageNumber())
                .pageSize(raw.getPageSize())
                .numberOfElements(raw.getNumberOfElements())
                .totalElements(raw.getTotalElements())
                .totalPages(raw.getTotalPages())
                .build();
    }

    @Override
    public long unreadCount(String username, NotifyClientAppRouter.WebApp app) {
        Criteria criteria = new Criteria();
        inboxScope(criteria, username, app);
        criteria.and("readAt").is(null);
        return mongoTemplate.count(new Query(criteria), NotifySendLog.class);
    }

    /**
     * Phạm vi hộp thư: của CHÍNH người đăng nhập, kênh WEB, đã gửi được, và thuộc phân hệ app WEB đang hỏi
     * phục vụ (14/10/2026 — mỗi web một hộp thư; lọc lúc đọc nên sửa phân hệ của app áp cả thông báo cũ).
     */
    private static void inboxScope(Criteria criteria, String username, NotifyClientAppRouter.WebApp app) {
        criteria.and(FIELD_RECIPIENT).is(username);
        criteria.and("channelCode").is(CHANNEL_WEB);
        criteria.and(FIELD_STATUS).is(NotifySendStatus.SENT.name());
        criteria.and("moduleCode").in(app.modules());
    }

    @Override
    public boolean markRead(String id, String username) {
        // Đọc kèm recipient: không cho đánh dấu đã đọc thông báo của người khác.
        return repository.findByIdAndRecipient(id, username)
                .map(doc -> {
                    if (doc.getReadAt() != null) {
                        // Đã đọc rồi thì không ghi lại — giữ đúng MỐC đọc đầu tiên.
                        return true;
                    }
                    doc.setReadAt(Instant.now());
                    repository.save(doc);
                    return true;
                })
                .orElse(false);
    }

    /**
     * {@code NotifySendLog} (bản ghi vận hành) → {@code InboxItemDto} (thứ người nhận được thấy).
     * Xem javadoc {@link InboxItemDto} để biết những field nào cố ý bị bỏ.
     */
    private static InboxItemDto toInboxItem(NotifySendLog doc, NotifyClientAppRouter.WebApp app) {
        return InboxItemDto.builder()
                .id(doc.getId())
                .eventCode(doc.getEventCode())
                .title(doc.getRenderedTitle())
                .body(doc.getRenderedBody())
                .contentType(doc.getContentType())
                .correlationId(doc.getCorrelationId())
                .link(app.link(doc.getLink()))
                .createdAt(doc.getCreatedAt())
                .readAt(doc.getReadAt())
                .build();
    }

    // region Nội bộ

    private Criteria build(NotifySendLogFilterRequest f) {
        List<Criteria> and = new ArrayList<>();
        eq(and, FIELD_EVENT_CODE, f.getEventCode());
        eq(and, "orgUnitCode", f.getOrgUnitCode());
        eq(and, "moduleCode", f.getModuleCode());
        eq(and, "channelCode", f.getChannelCode());
        eq(and, FIELD_RECIPIENT, f.getRecipient());
        eq(and, FIELD_STATUS, f.getStatus());
        eq(and, "correlationId", f.getCorrelationId());
        eq(and, "requestId", f.getRequestId());

        if (Boolean.TRUE.equals(f.getErrorOnly())) {
            and.add(Criteria.where(FIELD_STATUS).ne(NotifySendStatus.SENT.name()));
        }

        if (f.getCreatedFrom() != null || f.getCreatedTo() != null) {
            Criteria time = Criteria.where(FIELD_CREATED_AT);
            if (f.getCreatedFrom() != null) {
                time = time.gte(f.getCreatedFrom());
            }
            if (f.getCreatedTo() != null) {
                time = time.lte(f.getCreatedTo());
            }
            and.add(time);
        }

        if (StringUtils.hasText(f.getKeyword())) {
            // Pattern.quote: từ khoá là chuỗi người dùng dán vào, không phải regex. Thiếu quote
            // thì một dấu mở ngoặc làm cả query nổ, và người dùng chèn được regex tuỳ ý.
            //
            // KHÔNG làm query nhanh hơn: regex không neo đầu + ignore-case thì KHÔNG index nào
            // phục vụ được, mỗi lượt tìm là QUÉT TOÀN BỘ collection, mà renderedBody là field lớn
            // nhất. Kèm createdFrom/createdTo để thu hẹp trước khi quét; cần tìm nhanh thật thì
            // phải thêm text index.
            String safe = Pattern.quote(f.getKeyword().trim());
            and.add(new Criteria().orOperator(
                    Criteria.where("renderedTitle").regex(safe, "i"),
                    Criteria.where("renderedBody").regex(safe, "i")));
        }

        Criteria criteria = new Criteria();
        if (!and.isEmpty()) {
            criteria.andOperator(and.toArray(new Criteria[0]));
        }
        return criteria;
    }

    private static void eq(List<Criteria> and, String field, String value) {
        if (StringUtils.hasText(value)) {
            and.add(Criteria.where(field).is(value.trim()));
        }
    }

    private PageableResponse<NotifySendLog> page(Criteria criteria,
                                                 SearchRequest<NotifySendLogFilterRequest> request,
                                                 Sort forcedSort) {
        // FE gửi pagination.page 1-based -> phải trừ 1 (CLAUDE.md §13).
        int page = request.getPagination() != null ? Math.max(0, request.getPagination().getPage() - 1) : 0;
        int size = request.getPagination() != null ? request.getPagination().getSize() : 10;
        // Chặn trên: nội dung đã render có thể vài KB/dòng, size=100000 là kéo cả collection về heap.
        size = Math.clamp(size, 1, MAX_PAGE_SIZE);

        Sort sort = forcedSort != null ? forcedSort : sortOf(request);
        Pageable pageable = PageRequest.of(page, size, sort);

        Query query = new Query(criteria);
        // Đếm TRƯỚC khi gắn phân trang: with(pageable) đặt skip/limit lên chính đối tượng query,
        // và count có tính skip/limit -> đếm sau sẽ ra số của trang, không phải tổng.
        long total = mongoTemplate.count(query, NotifySendLog.class);
        List<NotifySendLog> content = mongoTemplate.find(query.with(pageable), NotifySendLog.class);

        return PageableResponse.<NotifySendLog>builder()
                .content(content)
                .pageNumber(page)
                .pageSize(size)
                .numberOfElements(content.size())
                .totalElements(total)
                .totalPages((int) Math.ceil((double) total / size))
                .build();
    }

    /**
     * Sắp xếp: mặc định mới nhất trước, tie-break bằng {@code _id}.
     *
     * <p>Thiếu tie-break thì nhiều dòng cùng {@code createdAt} (một sự kiện gửi cho 50 người ghi
     * trong cùng vài ms) sẽ nhảy thứ tự giữa các lần gọi → trang 2 lặp dòng của trang 1.
     *
     * <p><b>Chỉ nhận field trong {@link #SORTABLE_FIELDS}.</b> Không phải vấn đề bảo mật mà là
     * hiệu năng: sort trên field không index buộc Mongo gom cả kết quả vào bộ nhớ, và quá 100MB
     * là query bị Mongo từ chối — lỗi đó chỉ xuất hiện khi collection đã lớn, tức là trên môi
     * trường thật. Field lạ thì bỏ qua và dùng mặc định.
     */
    private Sort sortOf(SearchRequest<NotifySendLogFilterRequest> request) {
        List<Sort.Order> orders = new ArrayList<>();
        if (!ValidationUtils.isNullOrEmpty(request.getSorts())) {
            for (SortField s : request.getSorts()) {
                if (s.getField() == null || !SORTABLE_FIELDS.contains(s.getField())) {
                    log.debug("Bỏ qua sort theo field không index: {}", s.getField());
                    continue;
                }
                orders.add(s.getDirection() == SortDirection.ASC
                        ? Sort.Order.asc(s.getField()) : Sort.Order.desc(s.getField()));
            }
        }
        if (orders.isEmpty()) {
            orders.add(Sort.Order.desc(FIELD_CREATED_AT));
        }
        orders.add(Sort.Order.desc("_id"));
        return Sort.by(orders);
    }

    // endregion
}
