package com.fis.logging.processor.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.data.util.PageableUtils;
import com.fis.logging.processor.entity.HttpExchangeLog;
import com.fis.logging.processor.model.request.HttpExchangeLogFilterRequest;
import com.fis.logging.processor.model.response.HttpExchangeLogDetailRes;
import com.fis.logging.processor.model.response.HttpExchangeLogRes;
import com.fis.logging.processor.repository.HttpExchangeLogRepository;
import com.fis.logging.processor.service.HttpExchangeLogService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HttpExchangeLogServiceImpl implements HttpExchangeLogService {

    /**
     * Sắp mặc định: ưu tiên THỜI GIAN (mới nhất trước), {@code requestId} chỉ là khoá phụ để gom các
     * lượt gọi CÙNG mốc thời gian về liền nhau. Khớp index {@code ix_http_time_request}.
     *
     * <p>⚠️ {@code startedAt} lưu tới MILI GIÂY (đo DEV 13/10/2026: {@code 09:05:39.128}), nên khoá
     * phụ chỉ có tác dụng khi trùng tới ms. 2 lượt gọi của cùng một request KHÔNG nằm liền nhau —
     * request khác xảy ra ở giữa sẽ chen vào. Muốn xem trọn vết một request thì lọc
     * {@code filter.requestId}.
     */
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("startedAt"), Sort.Order.asc("requestId"));

    private final HttpExchangeLogRepository repository;
    private final MongoTemplate mongoTemplate;

    @Override
    public HttpExchangeLog save(HttpExchangeLog entity) {
        return repository.save(entity);
    }

    @Override
    public void saveAll(Iterable<HttpExchangeLog> entities) {
        repository.saveAll(entities);
    }

    @Override
    public PageableResponse<HttpExchangeLogRes> search(SearchRequest<HttpExchangeLogFilterRequest> request) {
        Pageable pageable = buildPageable(request);
        Query query = new Query(buildCriteria(request == null ? null : request.getFilter()));

        // Đếm TRƯỚC khi gắn skip/limit — Query là mutable, gắn phân trang rồi mới count sẽ ra sai.
        long total = mongoTemplate.count(query, HttpExchangeLog.class);
        List<HttpExchangeLog> rows = mongoTemplate.find(query.with(pageable), HttpExchangeLog.class);

        Page<HttpExchangeLog> page = new PageImpl<>(rows, pageable, total);
        return PageableUtils.toPageableResponseWithItemMapper(page, this::toRes);
    }

    @Override
    public HttpExchangeLogDetailRes findById(String id) {
        if (ValidationUtils.isNullOrEmpty(id)) {
            throw new NotFoundException("HttpExchangeLog", "id", id);
        }
        return repository.findById(id)
                .map(this::toDetailRes)
                .orElseThrow(() -> new NotFoundException("HttpExchangeLog", "id", id));
    }

    // region Internals

    /**
     * FE gửi {@code pagination.page} theo kiểu 1-based (quy ước của FE business, xem CLAUDE.md §13)
     * nên phải trừ 1.
     */
    private Pageable buildPageable(SearchRequest<HttpExchangeLogFilterRequest> request) {
        Pagination pagination = request == null ? null : request.getPagination();
        if (pagination == null) {
            pagination = new Pagination();
        }
        pagination.setPage(Math.max(0, pagination.getPage() - 1));

        boolean hasSort = request != null && !ValidationUtils.isNullOrEmpty(request.getSorts());
        return hasSort
                ? PageableUtils.build(pagination, request.getSorts())
                : PageableUtils.build(pagination, DEFAULT_SORT);
    }

    /** Ghép điều kiện động — field nào null/rỗng thì KHÔNG đưa vào query. */
    private Criteria buildCriteria(HttpExchangeLogFilterRequest f) {
        List<Criteria> and = new ArrayList<>();
        if (f == null) {
            return new Criteria();
        }

        addEq(and, "origin", trimUpper(f.getOrigin()));
        addEq(and, "appName", trim(f.getAppName()));
        addEq(and, "host", trim(f.getHost()));
        addEq(and, "port", f.getPort());
        addEq(and, "status", f.getStatus());
        addEq(and, "requestId", trim(f.getRequestId()));

        if (!ValidationUtils.isNullOrEmpty(f.getMethod())) {
            and.add(Criteria.where("method").regex("^" + Pattern.quote(f.getMethod().trim()) + "$", "i"));
        }
        if (!ValidationUtils.isNullOrEmpty(f.getPath())) {
            // khớp CHỨA, không phân biệt hoa thường; quote để ký tự regex trong path không phá query
            and.add(Criteria.where("path").regex(Pattern.quote(f.getPath().trim()), "i"));
        }
        if (f.getMinDurationMs() != null) {
            and.add(Criteria.where("durationMs").gte(f.getMinDurationMs()));
        }
        if (Boolean.TRUE.equals(f.getErrorOnly())) {
            and.add(new Criteria().orOperator(
                    Criteria.where("status").gte(400),
                    Criteria.where("error").ne(null)));
        }

        Criteria startedAt = buildStartedAtCriteria(f);
        if (startedAt != null) {
            and.add(startedAt);
        }

        return and.isEmpty() ? new Criteria() : new Criteria().andOperator(and.toArray(Criteria[]::new));
    }

    /**
     * Khoảng thời gian: gộp from/to vào MỘT criteria, khai 2 lần trên cùng field sẽ ghi đè nhau.
     *
     * <p>Mốc "đến" FE gửi tới GIÂY ({@code ...T23:59:59}) còn {@code startedAt} lưu tới mili giây
     * ⇒ {@code lte(23:59:59)} bỏ sót mọi lượt trong {@code 23:59:59.001–.999}. Mốc chẵn giây thì hiểu
     * là bao trọn giây đó: đổi sang {@code lt(mốc + 1 giây)}. Mốc có phần lẻ (client gửi tới ms) thì
     * giữ {@code lte} đúng như gửi.
     */
    private Criteria buildStartedAtCriteria(HttpExchangeLogFilterRequest f) {
        if (f.getStartedAtFrom() == null && f.getStartedAtTo() == null) {
            return null;
        }
        Criteria c = Criteria.where("startedAt");
        if (f.getStartedAtFrom() != null) {
            c = c.gte(f.getStartedAtFrom());
        }
        LocalDateTime to = f.getStartedAtTo();
        if (to != null) {
            c = to.getNano() == 0 ? c.lt(to.plusSeconds(1)) : c.lte(to);
        }
        return c;
    }

    private void addEq(List<Criteria> and, String field, Object value) {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            return;
        }
        and.add(Criteria.where(field).is(value));
    }

    private String trim(String v) {
        return v == null ? null : v.trim();
    }

    private String trimUpper(String v) {
        return v == null ? null : v.trim().toUpperCase();
    }

    /**
     * Service đích của lượt GỌI RA. Nguồn gốc là header {@code X-Target-Service}, nhưng chưa nơi nào
     * gắn header đó ⇒ đo DEV 13/10/2026: 624/624 lượt CLIENT có {@code targetService = null}.
     * Rơi về {@code host} của đường gọi — trong mạng docker host CHÍNH LÀ tên service
     * ({@code bpm-service-api}), gọi ra ngoài thì là tên miền ({@code fcm.googleapis.com}).
     *
     * <p>Làm lúc ĐỌC chứ không lúc ghi: phủ luôn log cũ đã ghi null. Lượt gọi vào (SERVER) không có
     * service đích — giữ null.
     */
    private String resolveTargetService(HttpExchangeLog e) {
        if (!ValidationUtils.isNullOrEmpty(e.getTargetService())) {
            return e.getTargetService();
        }
        return HttpExchangeLog.Origin.CLIENT.equals(e.getOrigin()) ? e.getHost() : null;
    }

    private HttpExchangeLogRes toRes(HttpExchangeLog e) {
        return HttpExchangeLogRes.builder()
                .id(e.getId())
                .origin(e.getOrigin())
                .requestId(e.getRequestId())
                .appName(e.getAppName())
                .method(e.getMethod())
                .scheme(e.getScheme())
                .host(e.getHost())
                .port(e.getPort())
                .path(e.getPath())
                .query(e.getQuery())
                .status(e.getStatus())
                .durationMs(e.getDurationMs())
                .username(e.getUsername())
                .remoteAddr(e.getRemoteAddr())
                .targetService(resolveTargetService(e))
                .startedAt(e.getStartedAt())
                .endedAt(e.getEndedAt())
                .hasError(!ValidationUtils.isNullOrEmpty(e.getError()))
                .build();
    }

    private HttpExchangeLogDetailRes toDetailRes(HttpExchangeLog e) {
        return HttpExchangeLogDetailRes.builder()
                .id(e.getId())
                .origin(e.getOrigin())
                .requestId(e.getRequestId())
                .appName(e.getAppName())
                .hostName(e.getHostName())
                .hostIp(e.getHostIp())
                .username(e.getUsername())
                .tenantId(e.getTenantId())
                .startedAt(e.getStartedAt())
                .endedAt(e.getEndedAt())
                .durationMs(e.getDurationMs())
                .remoteAddr(e.getRemoteAddr())
                .method(e.getMethod())
                .scheme(e.getScheme())
                .host(e.getHost())
                .port(e.getPort())
                .path(e.getPath())
                .query(e.getQuery())
                .targetService(resolveTargetService(e))
                .status(e.getStatus())
                .requestHeaders(e.getRequestHeaders())
                .requestBody(e.getRequestBody())
                .responseHeaders(e.getResponseHeaders())
                .responseBody(e.getResponseBody())
                .error(e.getError())
                .build();
    }

    // endregion
}
